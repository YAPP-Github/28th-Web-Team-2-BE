package com.looky.result.application;

import com.looky.characterpack.application.CharacterPackRepository;
import com.looky.result.domain.ResultQuadrantType;
import com.looky.survey.application.SurveyRecord;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Slf4j
final class ResultImageGenerationProcessor {

    private final ResultRepository resultRepository;
    private final ResultImageClient resultImageClient;
    private final ResultImageStorage resultImageStorage;
    private final CharacterPackRepository characterPackRepository;
    private final Executor resultImageGenerationExecutor;

    ResultImageGenerationProcessor(
            ResultRepository resultRepository,
            ResultImageClient resultImageClient,
            ResultImageStorage resultImageStorage,
            CharacterPackRepository characterPackRepository,
            Executor resultImageGenerationExecutor
    ) {
        this.resultRepository = resultRepository;
        this.resultImageClient = resultImageClient;
        this.resultImageStorage = resultImageStorage;
        this.characterPackRepository = characterPackRepository;
        this.resultImageGenerationExecutor = resultImageGenerationExecutor;
    }

    void process(
            SurveyRecord survey,
            List<ResultQuadrantRecord> imageWorkCandidates
    ) {
        String baseAssetKey = findBaseAssetKey(survey);
        List<CompletableFuture<Void>> imageFutures = new ArrayList<>();
        for (ResultQuadrantRecord quadrant : imageWorkCandidates) {
            imageFutures.add(generateAsync(survey, quadrant, baseAssetKey));
        }
        imageFutures.forEach(CompletableFuture::join);
    }

    private String findBaseAssetKey(SurveyRecord survey) {
        String packKey = survey.characterPackKey();
        String packVersion = survey.characterPackVersion();
        Optional<String> baseAssetKey = characterPackRepository.findBaseAssetKey(packKey, packVersion);
        return baseAssetKey.orElseThrow(() -> new IllegalStateException(
                "Character pack base asset not found. packKey=%s packVersion=%s"
                        .formatted(packKey, packVersion)));
    }

    private CompletableFuture<Void> generateAsync(
            SurveyRecord survey,
            ResultQuadrantRecord quadrant,
            String baseAssetKey
    ) {
        return CompletableFuture.runAsync(
                () -> generateQuadrantImage(survey, quadrant, baseAssetKey),
                resultImageGenerationExecutor
        );
    }

    private void generateQuadrantImage(
            SurveyRecord survey,
            ResultQuadrantRecord quadrant,
            String baseAssetKey
    ) {
        try {
            ResultImageGeneration imageGeneration = requestImage(survey, quadrant, baseAssetKey);
            saveImage(survey, quadrant, imageGeneration);
        } catch (RuntimeException imageException) {
            logImageFailure(survey, quadrant, imageException);
            resultRepository.markQuadrantImageFailed(survey.id(), quadrant.quadrantType(), imageException.getMessage());
        }
    }

    private ResultImageRequest imageRequest(ResultQuadrantRecord quadrant, String baseAssetKey) {
        String prompt = ResultImagePromptComposer.compose(quadrant);
        List<String> referenceAssetKeys = List.of(baseAssetKey);
        return new ResultImageRequest(prompt, referenceAssetKeys);
    }

    private ResultImageGeneration requestImage(
            SurveyRecord survey,
            ResultQuadrantRecord quadrant,
            String baseAssetKey
    ) {
        ResultImageRequest request = imageRequest(quadrant, baseAssetKey);
        logImageRequest(survey, quadrant, request);
        ResultImageGeneration generation = resultImageClient.generate(request);
        logImageResponse(survey, quadrant, generation);
        return generation;
    }

    private void saveImage(
            SurveyRecord survey,
            ResultQuadrantRecord quadrant,
            ResultImageGeneration generation
    ) {
        byte[] imageBytes = generation.imageBytes();
        logImageUsage(survey, quadrant, generation);
        long surveyId = survey.id();
        String surveyCode = survey.surveyCode();
        ResultQuadrantType quadrantType = quadrant.quadrantType();
        String key = resultImageStorage.upload(surveyCode, quadrantType, imageBytes);
        resultRepository.markQuadrantImageReady(surveyId, quadrantType, key, null);
        log.info(
                "result.image.ready surveyId={} surveyCode={} quadrant={} s3ObjectKey={}",
                surveyId, surveyCode, quadrantType, key
        );
    }

    private void logImageRequest(
            SurveyRecord survey,
            ResultQuadrantRecord quadrant,
            ResultImageRequest request
    ) {
        long surveyId = survey.id();
        String surveyCode = survey.surveyCode();
        ResultQuadrantType quadrantType = quadrant.quadrantType();
        String clientName = imageClientName();
        String clientModel = imageClientModel();
        log.info(
                "ai.image.request surveyId={} surveyCode={} quadrant={} source={} model={} reason=quadrant_image_generation referenceAssetKeys={} prompt=\n{}",
                surveyId, surveyCode, quadrantType, clientName, clientModel,
                request.referenceAssetKeys(), request.imagePrompt()
        );
    }

    private void logImageResponse(
            SurveyRecord survey,
            ResultQuadrantRecord quadrant,
            ResultImageGeneration generation
    ) {
        long surveyId = survey.id();
        String surveyCode = survey.surveyCode();
        ResultQuadrantType quadrantType = quadrant.quadrantType();
        String clientName = imageClientName();
        String clientModel = imageClientModel();
        byte[] imageBytes = generation.imageBytes();
        log.info(
                "ai.image.response surveyId={} surveyCode={} quadrant={} source={} model={} generatedBytes={}",
                surveyId, surveyCode, quadrantType, clientName, clientModel, imageBytes.length
        );
    }

    private void logImageFailure(
            SurveyRecord survey,
            ResultQuadrantRecord quadrant,
            RuntimeException exception
    ) {
        long surveyId = survey.id();
        String surveyCode = survey.surveyCode();
        ResultQuadrantType quadrantType = quadrant.quadrantType();
        String reason = exception.getMessage();
        log.warn(
                "result.image.failed surveyId={} surveyCode={} quadrant={} reason={}",
                surveyId, surveyCode, quadrantType, reason, exception
        );
    }

    private void logImageUsage(
            SurveyRecord survey,
            ResultQuadrantRecord quadrant,
            ResultImageGeneration generation
    ) {
        ResultAiUsage generationUsage = generation.usage();
        ResultAiUsage usage = ResultAiUsage.orEmpty(generationUsage);
        long surveyId = survey.id();
        String surveyCode = survey.surveyCode();
        ResultQuadrantType quadrantType = quadrant.quadrantType();
        String clientName = imageClientName();
        String clientModel = imageClientModel();
        log.info(
                "ai.image.usage surveyId={} surveyCode={} quadrant={} source={} model={} inputTokens={} outputTokens={} totalTokens={} cachedInputTokens={} reasoningOutputTokens={} textInputTokens={} imageInputTokens={}",
                surveyId, surveyCode, quadrantType, clientName, clientModel,
                usage.inputTokens(), usage.outputTokens(), usage.totalTokens(),
                usage.cachedInputTokens(), usage.reasoningOutputTokens(),
                usage.textInputTokens(), usage.imageInputTokens()
        );
    }

    private String imageClientName() {
        Class<?> clientClass = resultImageClient.getClass();
        return clientClass.getSimpleName();
    }

    private String imageClientModel() {
        return resultImageClient.modelName();
    }
}
