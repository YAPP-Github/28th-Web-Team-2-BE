package com.looky.result.application;

import com.looky.characterpack.application.CharacterPackRepository;
import com.looky.submission.application.SubmissionRepository;
import com.looky.survey.application.SurveyRecord;
import com.looky.survey.application.SurveyRepository;
import com.looky.survey.domain.ResultStatus;
import com.looky.result.domain.ResultGenerationPhase;
import com.looky.result.domain.QuadrantWorkStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.List;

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
                    String baseAssetKey = characterPackRepository.findBaseAssetKey(
                                    survey.characterPackKey(),
                                    survey.characterPackVersion()
                            )
                            .orElseThrow(() -> new IllegalStateException(
                                    "Character pack base asset not found. packKey=%s packVersion=%s"
                                            .formatted(survey.characterPackKey(), survey.characterPackVersion())));
                    List<CompletableFuture<Void>> imageFutures = imageWorkCandidates.stream()
                            .map(quadrant -> CompletableFuture.runAsync(
                                    () -> generateQuadrantImage(survey, quadrant, baseAssetKey),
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
            String baseAssetKey
    ) {
        try {
            ResultImageRequest request = new ResultImageRequest(
                    buildReferenceAwareImagePrompt(quadrant),
                    List.of(baseAssetKey)
            );
            log.info(
                    "ai.image.request surveyId={} surveyCode={} quadrant={} source={} model={} reason=quadrant_image_generation referenceAssetKeys={} prompt=\n{}",
                    survey.id(),
                    survey.surveyCode(),
                    quadrant.quadrantType(),
                    resultImageClient.getClass().getSimpleName(),
                    resultImageClient.modelName(),
                    request.referenceAssetKeys(),
                    request.imagePrompt()
            );
            ResultImageGeneration imageGeneration = resultImageClient.generate(request);
            byte[] imageBytes = imageGeneration.imageBytes();
            log.info(
                    "ai.image.response surveyId={} surveyCode={} quadrant={} source={} model={} generatedBytes={}",
                    survey.id(),
                    survey.surveyCode(),
                    quadrant.quadrantType(),
                    resultImageClient.getClass().getSimpleName(),
                    resultImageClient.modelName(),
                    imageBytes.length
            );
            logImageUsage(survey, quadrant, imageGeneration);
            String key = resultImageStorage.upload(
                    survey.surveyCode(),
                    quadrant.quadrantType(),
                    imageBytes
            );
            resultRepository.markQuadrantImageReady(survey.id(), quadrant.quadrantType(), key, null);
            log.info(
                    "result.image.ready surveyId={} surveyCode={} quadrant={} s3ObjectKey={}",
                    survey.id(),
                    survey.surveyCode(),
                    quadrant.quadrantType(),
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
            ResultImageGeneration generation
    ) {
        ResultAiUsage usage = generation.usage();
        log.info(
                "ai.image.usage surveyId={} surveyCode={} quadrant={} source={} model={} inputTokens={} outputTokens={} totalTokens={} cachedInputTokens={} reasoningOutputTokens={} textInputTokens={} imageInputTokens={}",
                survey.id(),
                survey.surveyCode(),
                quadrant.quadrantType(),
                resultImageClient.getClass().getSimpleName(),
                resultImageClient.modelName(),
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
        ResultQuadrantImage image = quadrant.image();
        return """
                [캐릭터 — 절대 동결 / DO NOT ALTER]
                Reference 이미지 = 이 햄스터의 디자인 기준(character sheet). 이목구비·비율·색·재질을 재해석하지 말고 100%% 동일하게 재현.
                눈: 레퍼의 크기·형태·간격·위치 그대로. 유광 블랙. (크게/반짝/변형 금지)
                코: 작은 분홍. 귀: 위치·크기·안쪽 핑크 유지.
                두상/얼굴 비율, 뺨 둥근 정도 유지. 체형: 둥근 몸, 손가락 없는 짧은 팔, 짧은 다리. 흰색 무광.
                입: 검정 윤곽선 없이 안쪽이 분홍인 벌린 입 (항상 이 형태, 검정 라인 두르지 말 것).
                바꾸는 건 오직 포즈·시선·소품·배경뿐. 얼굴 구조는 레퍼 그대로.

                [프레이밍 — 고정]
                세로 포트레이트. 캐릭터 중앙에 크게, 약간 여백(하단 라벨 자리). 이목구비 중심 세로 ~50%%.

                [색/스타일 — 고정]
                중채도 발랄+차분 톤, 무드에 맞춰 팔레트 통일. 부드러운 3D 렌더. 귀엽지만 담백.

                [제약 — 고정]
                과한 파스텔 도배 금지. 하트·별·반짝이·낙서 금지. 눈·입 형태 변경 금지. 벌린 입에 검정 라인 금지.
                다른 인물·캐릭터 그리지 말 것. 배경 복잡·디테일 과다 금지(군중·잡동사니 없음). 명시 안 된 소품 금지. 텍스트·워터마크·테두리 금지.

                [이번 카드 — 변수]
                상황/감정: %s
                시선: %s
                포즈: %s
                소품: %s
                배경: %s
                조명·톤: %s
                """.formatted(
                image.situationEmotion(),
                image.gaze(),
                image.pose(),
                image.props(),
                image.background(),
                image.lightingTone()
        );
    }
}
