package com.looky.result.application;

import com.looky.characterpack.application.CharacterPackRepository;
import com.looky.characterpack.application.CharacterPackVariantRecord;
import com.looky.submission.application.SubmissionRepository;
import com.looky.survey.application.SurveyRecord;
import com.looky.survey.application.SurveyRepository;
import com.looky.survey.domain.ResultStatus;
import com.looky.result.domain.ResultGenerationPhase;
import com.looky.result.domain.QuadrantWorkStatus;
import com.looky.result.domain.ResultQuadrantType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class ResultGenerationService {

    private final SurveyRepository surveyRepository;
    private final SubmissionRepository submissionRepository;
    private final ResultRepository resultRepository;
    private final ResultGeneratorClient resultGeneratorClient;
    private final ResultGenerationSourceReader sourceReader;
    private final ResultNarrativeClient narrativeClient;
    private final ResultGenerationPolicy resultGenerationPolicy;
    private final Clock clock;
    private final ResultImageClient resultImageClient;
    private final ResultImageStorage resultImageStorage;
    private final CharacterPackRepository characterPackRepository;
    private final Executor resultImageGenerationExecutor;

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
        this(surveyRepository, submissionRepository, resultRepository, resultGeneratorClient, sourceReader, narrativeClient, resultGenerationPolicy, clock, null, null, null, Runnable::run);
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
        this(surveyRepository, submissionRepository, resultRepository, resultGeneratorClient, sourceReader, narrativeClient, resultGenerationPolicy, clock, resultImageClient, resultImageStorage, characterPackRepository, Runnable::run);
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
        this.sourceReader = sourceReader;
        this.narrativeClient = narrativeClient;
        this.resultGenerationPolicy = resultGenerationPolicy;
        this.clock = clock;
        this.resultImageClient = resultImageClient;
        this.resultImageStorage = resultImageStorage;
        this.characterPackRepository = characterPackRepository;
        this.resultImageGenerationExecutor = resultImageGenerationExecutor;
    }

    public int generateReadyResults() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<SurveyRecord> candidates = surveyRepository.findResultGenerationCandidates(now);
        int generatedCount = 0;

        if (!candidates.isEmpty()) {
            log.info("result.generation.batch.started candidateCount={}", candidates.size());
        }
        for (SurveyRecord survey : candidates) {
            if (!isReadyToGenerate(survey, now)) {
                continue;
            }
            if (!surveyRepository.markGenerating(survey.id(), resultGenerationPolicy.maxAttempts())) {
                continue;
            }
            surveyRepository.updateGenerationPhase(survey.id(), ResultGenerationPhase.QUEUED);
            int attemptNumber = survey.resultGenerationAttemptCount() + 1;
            long peerSubmissionCount = submissionRepository.countCompletedPeerSubmissions(survey.id());
            log.info(
                    "result.generation.started surveyId={} surveyCode={} attempt={} peerSubmissionCount={} requiredPeerSubmissionCount={} resultAvailableAt={} narrativeExists={} imageClient={} imageModel={}",
                    survey.id(),
                    survey.surveyCode(),
                    attemptNumber,
                    peerSubmissionCount,
                    survey.requiredPeerSubmissionCount(),
                    survey.resultAvailableAt(),
                    resultRepository.hasNarrative(survey.id()),
                    resultImageClient == null ? "legacy-generator" : resultImageClient.getClass().getSimpleName(),
                    resultImageClient == null ? null : resultImageClient.modelName()
            );

            try {
                if (!resultRepository.hasNarrative(survey.id())) {
                    surveyRepository.updateGenerationPhase(survey.id(), ResultGenerationPhase.NARRATIVE_GENERATING);
                    List<ResultAnswerAdjectiveRecord> answers = sourceReader.readCompletedAnswers(survey.id());
                    String narrativePrompt = ResultNarrativePromptComposer.compose(answers);
                    log.info(
                            "ai.narrative.request surveyId={} surveyCode={} source={} model={} reason=narrative_missing answerCount={} instructions=\n{}\ninput=\n{}",
                            survey.id(),
                            survey.surveyCode(),
                            narrativeClient.getClass().getSimpleName(),
                            narrativeClient.modelName(),
                            answers.size(),
                            ResultPromptTemplates.NARRATIVE_INSTRUCTIONS,
                            narrativePrompt
                    );
                    ResultNarrativeGeneration narrativeGeneration = narrativeClient.generate(answers);
                    ResultNarrative narrative = narrativeGeneration.narrative();
                    log.info(
                            "ai.narrative.response surveyId={} surveyCode={} source={} model={} overallKeyword={} response={}",
                            survey.id(),
                            survey.surveyCode(),
                            narrativeClient.getClass().getSimpleName(),
                            narrativeClient.modelName(),
                            narrative.overview().keyword(),
                            narrative
                    );
                    logNarrativeUsage(survey, narrativeGeneration);
                    resultRepository.saveNarrative(survey.id(), answers, narrative, now);
                    log.info(
                            "result.narrative.saved surveyId={} surveyCode={} answerCount={} overallKeyword={} quadrantCount={}",
                            survey.id(),
                            survey.surveyCode(),
                            answers.size(),
                            narrative.overview().keyword(),
                            narrative.quadrants().size()
                    );
                }
                if (resultImageClient == null) {
                    GeneratedResult generatedResult = resultGeneratorClient.generate(new ResultGenerationRequest(survey, submissionRepository.countCompletedPeerSubmissions(survey.id())));
                    resultRepository.saveReadyResult(survey.id(), generatedResult.toQuadrants(), now);
                    ResultRecord readyResult = resultRepository.findBySurveyId(survey.id()).orElseThrow();
                    log.info(
                            "result.ready surveyId={} surveyCode={} overviewKeyword={} quadrantStatuses={} selectedVariantKeys={}",
                            survey.id(),
                            survey.surveyCode(),
                            readyResult.overview() == null ? null : readyResult.overview().keyword(),
                            ResultLogSummary.quadrantStatuses(readyResult),
                            ResultLogSummary.selectedVariantKeys(readyResult)
                    );
                    generatedCount++;
                } else {
                    List<ResultQuadrantRecord> imageWorkCandidates = resultRepository.findImageWorkCandidates(survey.id(), resultGenerationPolicy.maxAttempts());
                    if (!imageWorkCandidates.isEmpty()) {
                        surveyRepository.updateGenerationPhase(
                                survey.id(),
                                imageWorkCandidates.stream().anyMatch(quadrant -> quadrant.workStatus() == QuadrantWorkStatus.FAILED)
                                        ? ResultGenerationPhase.RETRYING
                                        : ResultGenerationPhase.IMAGE_GENERATING
                        );
                    }
                    List<CharacterPackVariantRecord> referenceVariants = characterPackRepository.findReferenceVariants(
                            survey.characterPackKey(),
                            survey.characterPackVersion()
                    );
                    Map<ResultQuadrantType, CharacterPackVariantRecord> variantsByQuadrant = indexVariantsByQuadrant(
                            survey,
                            referenceVariants
                    );
                    String baseAssetKey = resolveBaseAssetKey(
                            survey,
                            referenceVariants
                    );
                    List<CompletableFuture<Void>> imageFutures = imageWorkCandidates.stream()
                            .map(quadrant -> CompletableFuture.runAsync(
                                    () -> generateQuadrantImage(survey, quadrant, variantsByQuadrant, baseAssetKey),
                                    resultImageGenerationExecutor
                            ))
                            .toList();
                    imageFutures.forEach(CompletableFuture::join);
                    ResultRecord result = resultRepository.findBySurveyId(survey.id()).orElseThrow();
                    if (result.quadrants().stream().allMatch(quadrant -> quadrant.workStatus() == QuadrantWorkStatus.IMAGE_READY)) {
                        resultRepository.saveReadyResult(survey.id(), result.quadrants(), now);
                        ResultRecord readyResult = resultRepository.findBySurveyId(survey.id()).orElseThrow();
                        log.info(
                                "result.ready surveyId={} surveyCode={} overviewKeyword={} quadrantStatuses={} selectedVariantKeys={}",
                                survey.id(),
                                survey.surveyCode(),
                                readyResult.overview() == null ? null : readyResult.overview().keyword(),
                                ResultLogSummary.quadrantStatuses(readyResult),
                                ResultLogSummary.selectedVariantKeys(readyResult)
                        );
                        generatedCount++;
                    } else if (result.quadrants().stream().anyMatch(quadrant -> quadrant.workStatus() == QuadrantWorkStatus.FAILED
                            && quadrant.attemptCount() >= resultGenerationPolicy.maxAttempts())) {
                        markFailed(survey, attemptNumber, "quadrant image retries exhausted");
                    } else if (result.quadrants().stream().anyMatch(quadrant -> quadrant.workStatus() == QuadrantWorkStatus.FAILED)) {
                        surveyRepository.updateGenerationPhase(survey.id(), ResultGenerationPhase.RETRYING);
                    }
                }
            } catch (RuntimeException exception) {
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
                } else {
                    surveyRepository.updateGenerationPhase(survey.id(), ResultGenerationPhase.QUEUED);
                }
            }
        }

        if (generatedCount > 0) {
            log.info("result.generation.batch.completed generatedCount={}", generatedCount);
        }
        return generatedCount;
    }

    private void generateQuadrantImage(
            SurveyRecord survey,
            ResultQuadrantRecord quadrant,
            Map<ResultQuadrantType, CharacterPackVariantRecord> variantsByQuadrant,
            String baseAssetKey
    ) {
        try {
            CharacterPackVariantRecord variant = variantsByQuadrant.get(quadrant.quadrantType());
            if (variant == null) {
                throw new IllegalStateException("Character pack variant not found for quadrant=" + quadrant.quadrantType());
            }
            ResultImageRequest request = new ResultImageRequest(
                    buildReferenceAwareImagePrompt(quadrant),
                    List.of(baseAssetKey, variant.assetKey())
            );
            log.info(
                    "ai.image.request surveyId={} surveyCode={} quadrant={} source={} model={} reason=quadrant_image_generation selectedVariantKey={} referenceAssetKeys={} prompt=\n{}",
                    survey.id(),
                    survey.surveyCode(),
                    quadrant.quadrantType(),
                    resultImageClient.getClass().getSimpleName(),
                    resultImageClient.modelName(),
                    variant.variantKey(),
                    request.referenceAssetKeys(),
                    request.imagePrompt()
            );
            ResultImageGeneration imageGeneration = resultImageClient.generate(request);
            byte[] imageBytes = imageGeneration.imageBytes();
            log.info(
                    "ai.image.response surveyId={} surveyCode={} quadrant={} source={} model={} selectedVariantKey={} generatedBytes={}",
                    survey.id(),
                    survey.surveyCode(),
                    quadrant.quadrantType(),
                    resultImageClient.getClass().getSimpleName(),
                    resultImageClient.modelName(),
                    variant.variantKey(),
                    imageBytes.length
            );
            logImageUsage(survey, quadrant, variant, imageGeneration);
            String key = resultImageStorage.upload(
                    survey.surveyCode(),
                    quadrant.quadrantType(),
                    imageBytes
            );
            resultRepository.markQuadrantImageReady(survey.id(), quadrant.quadrantType(), key, variant.variantKey());
            log.info(
                    "result.image.ready surveyId={} surveyCode={} quadrant={} selectedVariantKey={} s3ObjectKey={}",
                    survey.id(),
                    survey.surveyCode(),
                    quadrant.quadrantType(),
                    variant.variantKey(),
                    key
            );
        } catch (RuntimeException imageException) {
            log.warn(
                    "result.image.failed surveyId={} surveyCode={} quadrant={} reason={}",
                    survey.id(),
                    survey.surveyCode(),
                    quadrant.quadrantType(),
                    imageException.getMessage(),
                    imageException
            );
            resultRepository.markQuadrantImageFailed(survey.id(), quadrant.quadrantType(), imageException.getMessage());
        }
    }

    private void logNarrativeUsage(SurveyRecord survey, ResultNarrativeGeneration generation) {
        ResultAiUsage usage = generation.usage();
        log.info(
                "ai.narrative.usage surveyId={} surveyCode={} source={} model={} inputTokens={} outputTokens={} totalTokens={} cachedInputTokens={} reasoningOutputTokens={} textInputTokens={} imageInputTokens={}",
                survey.id(),
                survey.surveyCode(),
                narrativeClient.getClass().getSimpleName(),
                narrativeClient.modelName(),
                inputTokens(usage),
                outputTokens(usage),
                totalTokens(usage),
                cachedInputTokens(usage),
                reasoningOutputTokens(usage),
                textInputTokens(usage),
                imageInputTokens(usage)
        );
    }

    private void logImageUsage(
            SurveyRecord survey,
            ResultQuadrantRecord quadrant,
            CharacterPackVariantRecord variant,
            ResultImageGeneration generation
    ) {
        ResultAiUsage usage = generation.usage();
        log.info(
                "ai.image.usage surveyId={} surveyCode={} quadrant={} source={} model={} selectedVariantKey={} inputTokens={} outputTokens={} totalTokens={} cachedInputTokens={} reasoningOutputTokens={} textInputTokens={} imageInputTokens={}",
                survey.id(),
                survey.surveyCode(),
                quadrant.quadrantType(),
                resultImageClient.getClass().getSimpleName(),
                resultImageClient.modelName(),
                variant.variantKey(),
                inputTokens(usage),
                outputTokens(usage),
                totalTokens(usage),
                cachedInputTokens(usage),
                reasoningOutputTokens(usage),
                textInputTokens(usage),
                imageInputTokens(usage)
        );
    }

    private static Long inputTokens(ResultAiUsage usage) {
        return usage == null ? null : usage.inputTokens();
    }

    private static Long outputTokens(ResultAiUsage usage) {
        return usage == null ? null : usage.outputTokens();
    }

    private static Long totalTokens(ResultAiUsage usage) {
        return usage == null ? null : usage.totalTokens();
    }

    private static Long cachedInputTokens(ResultAiUsage usage) {
        return usage == null ? null : usage.cachedInputTokens();
    }

    private static Long reasoningOutputTokens(ResultAiUsage usage) {
        return usage == null ? null : usage.reasoningOutputTokens();
    }

    private static Long textInputTokens(ResultAiUsage usage) {
        return usage == null ? null : usage.textInputTokens();
    }

    private static Long imageInputTokens(ResultAiUsage usage) {
        return usage == null ? null : usage.imageInputTokens();
    }

    private boolean isReadyToGenerate(SurveyRecord survey, OffsetDateTime now) {
        return submissionRepository.existsCompletedSelfSubmission(survey.id())
                && (submissionRepository.countCompletedPeerSubmissions(survey.id()) >= survey.requiredPeerSubmissionCount()
                        || !survey.resultAvailableAt().isAfter(now));
    }

    private void markFailed(SurveyRecord survey, int attemptNumber, String reason) {
        try {
            surveyRepository.updateResultStatus(survey.id(), ResultStatus.FAILED);
            surveyRepository.updateGenerationPhase(survey.id(), null);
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

    private String buildReferenceAwareImagePrompt(ResultQuadrantRecord quadrant) {
        return """
                The hamster character in the attached reference images is our product character.
                Use the references only to preserve the hamster's core identity, proportions, color palette, and illustration style.
                Do not copy the exact pose, scene, composition, background, props, or facial expression from any reference image.
                Create a fresh illustration with a distinct scene, camera angle, pose, expression, and mood for this Johari Window quadrant.
                얼굴 이목구비 눈코입, 체형, 색상, 스타일은 모두 유지해줘.
                하얀색 무광의 귀여운 햄스터 3D 랜더링 이미지, 검정색 눈과 입만 살짝 유광, 얼굴의 이목구비 눈코입, 체형, 색상, 스타일 모두 유지.
                이번 이미지는 %s을 표현해줘.
                캐릭터의 표정, 포즈, 소품은 해당 상황이 한눈에 드러나게 바꾸되, 배경은 캐릭터를 돋보이게 하는 저밀도 배경으로 구성해줘.
                복잡한 오브젝트는 최소화하고, 큰 면 위주의 단순한 배경, 약간의 부드러운 파스텔 컬러, 여백이 많은 구성을 사용해줘.
                캐릭터는 화면 중앙에 크게 배치하고, 배경 요소는 보조적으로만 넣어줘.
                """.formatted(quadrant.imagePrompt());
    }

    private Map<ResultQuadrantType, CharacterPackVariantRecord> indexVariantsByQuadrant(
            SurveyRecord survey,
            List<CharacterPackVariantRecord> referenceVariants
    ) {
        if (referenceVariants.isEmpty()) {
            throw new IllegalStateException("Character pack reference variants not found. packKey=%s packVersion=%s"
                    .formatted(survey.characterPackKey(), survey.characterPackVersion()));
        }
        EnumMap<ResultQuadrantType, CharacterPackVariantRecord> variantsByQuadrant = new EnumMap<>(ResultQuadrantType.class);
        for (CharacterPackVariantRecord referenceVariant : referenceVariants) {
            CharacterPackVariantRecord duplicate = variantsByQuadrant.putIfAbsent(referenceVariant.quadrantType(), referenceVariant);
            if (duplicate != null) {
                throw new IllegalStateException("Duplicate character pack reference variant. packKey=%s packVersion=%s quadrant=%s"
                        .formatted(survey.characterPackKey(), survey.characterPackVersion(), referenceVariant.quadrantType()));
            }
        }
        EnumSet<ResultQuadrantType> missingQuadrants = EnumSet.allOf(ResultQuadrantType.class);
        missingQuadrants.removeAll(variantsByQuadrant.keySet());
        if (!missingQuadrants.isEmpty()) {
            throw new IllegalStateException("Character pack reference variants are incomplete. packKey=%s packVersion=%s missingQuadrants=%s"
                    .formatted(survey.characterPackKey(), survey.characterPackVersion(), missingQuadrants));
        }
        return variantsByQuadrant;
    }

    private String resolveBaseAssetKey(
            SurveyRecord survey,
            List<CharacterPackVariantRecord> referenceVariants
    ) {
        String baseAssetKey = referenceVariants.getFirst().baseAssetKey();
        for (CharacterPackVariantRecord referenceVariant : referenceVariants) {
            if (!baseAssetKey.equals(referenceVariant.baseAssetKey())) {
                throw new IllegalStateException("Character pack reference variants disagree on base asset. packKey=%s packVersion=%s"
                        .formatted(survey.characterPackKey(), survey.characterPackVersion()));
            }
        }
        return baseAssetKey;
    }
}
