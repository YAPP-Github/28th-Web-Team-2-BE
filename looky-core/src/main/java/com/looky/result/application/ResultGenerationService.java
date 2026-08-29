package com.looky.result.application;

import com.looky.characterpack.application.CharacterPackRepository;
import com.looky.result.domain.QuadrantWorkStatus;
import com.looky.result.domain.ResultGenerationPhase;
import com.looky.submission.application.SubmissionRepository;
import com.looky.survey.application.SurveyRecord;
import com.looky.survey.application.SurveyRepository;
import com.looky.survey.domain.ResultStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;

@Service
@Slf4j
public class ResultGenerationService {

    private final SurveyRepository surveyRepository;
    private final SubmissionRepository submissionRepository;
    private final ResultRepository resultRepository;
    private final ResultGeneratorClient resultGeneratorClient;
    private final ResultGenerationPolicy resultGenerationPolicy;
    private final Clock clock;
    private final ResultImageClient resultImageClient;
    private final ResultNarrativeGenerationProcessor resultNarrativeGenerationProcessor;
    private final ResultImageGenerationProcessor resultImageGenerationProcessor;

    public ResultGenerationService(
            SurveyRepository surveyRepository,
            SubmissionRepository submissionRepository,
            ResultRepository resultRepository,
            ResultGeneratorClient resultGeneratorClient,
            ResultGenerationSourceReader sourceReader,
            ResultNarrativeClient narrativeClient,
            ResultGenerationPolicy resultGenerationPolicy,
            Clock clock
    ) {
        this(
                surveyRepository,
                submissionRepository,
                resultRepository,
                resultGeneratorClient,
                sourceReader,
                narrativeClient,
                resultGenerationPolicy,
                clock,
                null,
                null,
                null,
                Runnable::run
        );
    }

    public ResultGenerationService(
            SurveyRepository surveyRepository,
            SubmissionRepository submissionRepository,
            ResultRepository resultRepository,
            ResultGeneratorClient resultGeneratorClient,
            ResultGenerationSourceReader sourceReader,
            ResultNarrativeClient narrativeClient,
            ResultGenerationPolicy resultGenerationPolicy,
            Clock clock,
            ResultImageClient resultImageClient,
            ResultImageStorage resultImageStorage,
            CharacterPackRepository characterPackRepository
    ) {
        this(
                surveyRepository,
                submissionRepository,
                resultRepository,
                resultGeneratorClient,
                sourceReader,
                narrativeClient,
                resultGenerationPolicy,
                clock,
                resultImageClient,
                resultImageStorage,
                characterPackRepository,
                Runnable::run
        );
    }

    @Autowired
    public ResultGenerationService(
            SurveyRepository surveyRepository,
            SubmissionRepository submissionRepository,
            ResultRepository resultRepository,
            ResultGeneratorClient resultGeneratorClient,
            ResultGenerationSourceReader sourceReader,
            ResultNarrativeClient narrativeClient,
            ResultGenerationPolicy resultGenerationPolicy,
            Clock clock,
            ResultImageClient resultImageClient,
            ResultImageStorage resultImageStorage,
            CharacterPackRepository characterPackRepository,
            @Qualifier("resultImageGenerationExecutor") Executor resultImageGenerationExecutor
    ) {
        this.surveyRepository = surveyRepository;
        this.submissionRepository = submissionRepository;
        this.resultRepository = resultRepository;
        this.resultGeneratorClient = resultGeneratorClient;
        this.resultGenerationPolicy = resultGenerationPolicy;
        this.clock = clock;
        this.resultImageClient = resultImageClient;
        this.resultNarrativeGenerationProcessor = new ResultNarrativeGenerationProcessor(
                resultRepository,
                surveyRepository,
                sourceReader,
                narrativeClient
        );
        this.resultImageGenerationProcessor = new ResultImageGenerationProcessor(
                resultRepository,
                resultImageClient,
                resultImageStorage,
                characterPackRepository,
                resultImageGenerationExecutor
        );
    }

    public int generateReadyResults() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<SurveyRecord> candidates = surveyRepository.findResultGenerationCandidates();
        logBatchStarted(candidates);
        int generatedCount = 0;

        for (SurveyRecord survey : candidates) {
            generatedCount += generateResult(survey, now);
        }

        logBatchCompleted(generatedCount);
        return generatedCount;
    }

    private int generateResult(SurveyRecord survey, OffsetDateTime generatedAt) {
        if (!isReadyToGenerate(survey)) {
            return 0;
        }
        if (!surveyRepository.markGenerating(survey.id(), resultGenerationPolicy.maxAttempts())) {
            return 0;
        }
        surveyRepository.updateGenerationPhase(survey.id(), ResultGenerationPhase.QUEUED);
        int attemptNumber = survey.resultGenerationAttemptCount() + 1;
        long peerSubmissionCount = submissionRepository.countCompletedPeerSubmissions(survey.id());
        logGenerationStarted(survey, attemptNumber, peerSubmissionCount);

        try {
            return processClaimedResult(survey, generatedAt, attemptNumber);
        } catch (RuntimeException exception) {
            handleGenerationFailure(survey, attemptNumber, exception);
            return 0;
        }
    }

    private int processClaimedResult(
            SurveyRecord survey,
            OffsetDateTime generatedAt,
            int attemptNumber
    ) {
        generateNarrativeIfMissing(survey, generatedAt);
        if (resultImageClient == null) {
            generateLegacyResult(survey, generatedAt);
            return 1;
        }
        return generateImages(survey, generatedAt, attemptNumber);
    }

    private void generateNarrativeIfMissing(SurveyRecord survey, OffsetDateTime generatedAt) {
        if (resultRepository.hasNarrative(survey.id())) {
            return;
        }
        resultNarrativeGenerationProcessor.process(survey, generatedAt);
    }

    private int generateImages(
            SurveyRecord survey,
            OffsetDateTime generatedAt,
            int attemptNumber
    ) {
        List<ResultQuadrantRecord> imageWorkCandidates = resultRepository.findImageWorkCandidates(
                survey.id(),
                resultGenerationPolicy.maxAttempts()
        );
        updateImageGenerationPhase(survey, imageWorkCandidates);
        resultImageGenerationProcessor.process(survey, imageWorkCandidates);
        return completeImageGeneration(survey, generatedAt, attemptNumber);
    }

    private int completeImageGeneration(
            SurveyRecord survey,
            OffsetDateTime generatedAt,
            int attemptNumber
    ) {
        ResultQuadrants quadrants = findResult(survey.id()).quadrants();
        if (quadrants.allImagesReady()) {
            saveReadyResult(survey, quadrants.toList(), generatedAt);
            return 1;
        }
        if (quadrants.hasExhaustedRetries(resultGenerationPolicy.maxAttempts())) {
            markFailed(survey, attemptNumber, "quadrant image retries exhausted");
            return 0;
        }
        if (quadrants.hasFailed()) {
            surveyRepository.updateGenerationPhase(survey.id(), ResultGenerationPhase.RETRYING);
        }
        return 0;
    }

    private void updateImageGenerationPhase(
            SurveyRecord survey,
            List<ResultQuadrantRecord> imageWorkCandidates
    ) {
        if (imageWorkCandidates.isEmpty()) {
            return;
        }
        surveyRepository.updateGenerationPhase(
                survey.id(),
                imageGenerationPhase(imageWorkCandidates)
        );
    }

    private void logBatchStarted(List<SurveyRecord> candidates) {
        if (candidates.isEmpty()) {
            return;
        }
        log.info("result.generation.batch.started candidateCount={}", candidates.size());
    }

    private void logBatchCompleted(int generatedCount) {
        if (generatedCount > 0) {
            log.info("result.generation.batch.completed generatedCount={}", generatedCount);
        }
    }

    private void logGenerationStarted(
            SurveyRecord survey,
            int attemptNumber,
            long peerSubmissionCount
    ) {
        log.info(
                "result.generation.started surveyId={} surveyCode={} attempt={} peerSubmissionCount={} requiredPeerSubmissionCount={} resultAvailableAt={} narrativeExists={} imageClient={} imageModel={}",
                survey.id(),
                survey.surveyCode(),
                attemptNumber,
                peerSubmissionCount,
                survey.requiredPeerSubmissionCount(),
                survey.resultAvailableAt(),
                resultRepository.hasNarrative(survey.id()),
                imageClientName(),
                imageClientModel()
        );
    }

    private void handleGenerationFailure(
            SurveyRecord survey,
            int attemptNumber,
            RuntimeException exception
    ) {
        log.warn(
                "result.generation.failed surveyId={} surveyCode={} attempt={} reason={}",
                survey.id(),
                survey.surveyCode(),
                attemptNumber,
                exception.getMessage(),
                exception
        );
        if (attemptNumber >= resultGenerationPolicy.maxAttempts()) {
            markFailed(survey, attemptNumber, exception.getMessage());
            return;
        }
        surveyRepository.updateGenerationPhase(survey.id(), ResultGenerationPhase.QUEUED);
    }

    private void generateLegacyResult(SurveyRecord survey, OffsetDateTime generatedAt) {
        long surveyId = survey.id();
        GeneratedResult generatedResult = resultGeneratorClient.generate(
                new ResultGenerationRequest(
                        survey,
                        submissionRepository.countCompletedPeerSubmissions(surveyId)
                )
        );
        saveReadyResult(survey, generatedResult.toQuadrants(), generatedAt);
    }

    private void saveReadyResult(
            SurveyRecord survey,
            List<ResultQuadrantRecord> quadrants,
            OffsetDateTime readyAt
    ) {
        long surveyId = survey.id();
        resultRepository.saveReadyResult(surveyId, quadrants, readyAt);
        ResultRecord readyResult = findResult(surveyId);
        log.info(
                "result.ready surveyId={} surveyCode={} overviewKeyword={} quadrantStatuses={} selectedVariantKeys={}",
                survey.id(),
                survey.surveyCode(),
                overviewKeyword(readyResult),
                ResultLogSummary.quadrantStatuses(readyResult),
                ResultLogSummary.selectedVariantKeys(readyResult)
        );
    }

    private ResultRecord findResult(long surveyId) {
        Optional<ResultRecord> result = resultRepository.findBySurveyId(surveyId);
        return result.orElseThrow();
    }

    private static String overviewKeyword(ResultRecord result) {
        ResultOverviewRecord overview = result.overview();
        if (overview == null) {
            return null;
        }
        return overview.keyword();
    }

    private static ResultGenerationPhase imageGenerationPhase(
            List<ResultQuadrantRecord> imageWorkCandidates
    ) {
        for (ResultQuadrantRecord quadrant : imageWorkCandidates) {
            if (quadrant.workStatus() == QuadrantWorkStatus.FAILED) {
                return ResultGenerationPhase.RETRYING;
            }
        }
        return ResultGenerationPhase.IMAGE_GENERATING;
    }

    private String imageClientName() {
        if (resultImageClient == null) {
            return "legacy-generator";
        }
        Class<?> clientClass = resultImageClient.getClass();
        return clientClass.getSimpleName();
    }

    private String imageClientModel() {
        if (resultImageClient == null) {
            return null;
        }
        return resultImageClient.modelName();
    }

    private boolean isReadyToGenerate(SurveyRecord survey) {
        long surveyId = survey.id();
        if (!submissionRepository.existsCompletedSelfSubmission(surveyId)) {
            return false;
        }
        long peerSubmissionCount = submissionRepository.countCompletedPeerSubmissions(surveyId);
        return peerSubmissionCount >= survey.requiredPeerSubmissionCount();
    }

    private void markFailed(SurveyRecord survey, int attemptNumber, String reason) {
        long surveyId = survey.id();
        try {
            surveyRepository.updateResultStatus(surveyId, ResultStatus.FAILED);
            surveyRepository.updateGenerationPhase(surveyId, null);
            log.error(
                    "result.failed surveyId={} surveyCode={} attempt={} reason={}",
                    survey.id(),
                    survey.surveyCode(),
                    attemptNumber,
                    reason
            );
        } catch (RuntimeException exception) {
            log.error("result.failed.marking-error surveyId={} surveyCode={}", survey.id(), survey.surveyCode(), exception);
        }
    }

}
