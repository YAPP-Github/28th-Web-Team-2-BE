package com.looky.result.application;

import com.looky.result.domain.ResultGenerationPhase;
import com.looky.survey.application.SurveyRecord;
import com.looky.survey.application.SurveyRepository;
import lombok.extern.slf4j.Slf4j;

import java.time.OffsetDateTime;
import java.util.List;

@Slf4j
final class ResultNarrativeGenerationProcessor {

    private final ResultRepository resultRepository;
    private final SurveyRepository surveyRepository;
    private final ResultGenerationSourceReader sourceReader;
    private final ResultNarrativeClient narrativeClient;

    ResultNarrativeGenerationProcessor(
            ResultRepository resultRepository,
            SurveyRepository surveyRepository,
            ResultGenerationSourceReader sourceReader,
            ResultNarrativeClient narrativeClient
    ) {
        this.resultRepository = resultRepository;
        this.surveyRepository = surveyRepository;
        this.sourceReader = sourceReader;
        this.narrativeClient = narrativeClient;
    }

    void process(SurveyRecord survey, OffsetDateTime generatedAt) {
        surveyRepository.updateGenerationPhase(survey.id(), ResultGenerationPhase.NARRATIVE_GENERATING);
        List<ResultAnswerAdjectiveRecord> answers = sourceReader.readCompletedAnswers(survey.id());
        ResultNarrativeGeneration generation = generateNarrative(survey, answers);
        ResultNarrative narrative = generation.narrative();
        logNarrativeUsage(survey, generation);
        resultRepository.saveNarrative(survey.id(), answers, narrative, generatedAt);
        logNarrativeSaved(survey, answers, narrative);
    }

    private ResultNarrativeGeneration generateNarrative(
            SurveyRecord survey,
            List<ResultAnswerAdjectiveRecord> answers
    ) {
        String narrativePrompt = ResultNarrativePromptComposer.compose(answers);
        logNarrativeRequest(survey, answers, narrativePrompt);
        ResultNarrativeGeneration generation = narrativeClient.generate(answers);
        logNarrativeResponse(survey, generation.narrative());
        return generation;
    }

    private void logNarrativeRequest(
            SurveyRecord survey,
            List<ResultAnswerAdjectiveRecord> answers,
            String narrativePrompt
    ) {
        long surveyId = survey.id();
        String surveyCode = survey.surveyCode();
        String clientName = narrativeClientName();
        String clientModel = narrativeClientModel();
        log.info(
                "ai.narrative.request surveyId={} surveyCode={} source={} model={} reason=narrative_missing answerCount={} instructions=\n{}\ninput=\n{}",
                surveyId,
                surveyCode,
                clientName,
                clientModel,
                answers.size(),
                ResultPromptTemplates.NARRATIVE_INSTRUCTIONS,
                narrativePrompt
        );
    }

    private void logNarrativeResponse(SurveyRecord survey, ResultNarrative narrative) {
        ResultNarrative.Overview overview = narrative.overview();
        String keyword = overview.keyword();
        long surveyId = survey.id();
        String surveyCode = survey.surveyCode();
        String clientName = narrativeClientName();
        String clientModel = narrativeClientModel();
        log.info(
                "ai.narrative.response surveyId={} surveyCode={} source={} model={} overallKeyword={} response={}",
                surveyId,
                surveyCode,
                clientName,
                clientModel,
                keyword,
                narrative
        );
    }

    private void logNarrativeSaved(
            SurveyRecord survey,
            List<ResultAnswerAdjectiveRecord> answers,
            ResultNarrative narrative
    ) {
        ResultNarrative.Overview overview = narrative.overview();
        String keyword = overview.keyword();
        int quadrantCount = narrative.quadrants().size();
        long surveyId = survey.id();
        String surveyCode = survey.surveyCode();
        log.info(
                "result.narrative.saved surveyId={} surveyCode={} answerCount={} overallKeyword={} quadrantCount={}",
                surveyId,
                surveyCode,
                answers.size(),
                keyword,
                quadrantCount
        );
    }

    private void logNarrativeUsage(SurveyRecord survey, ResultNarrativeGeneration generation) {
        ResultAiUsage generationUsage = generation.usage();
        ResultAiUsage usage = ResultAiUsage.orEmpty(generationUsage);
        long surveyId = survey.id();
        String surveyCode = survey.surveyCode();
        String clientName = narrativeClientName();
        String clientModel = narrativeClientModel();
        log.info(
                "ai.narrative.usage surveyId={} surveyCode={} source={} model={} inputTokens={} outputTokens={} totalTokens={} cachedInputTokens={} reasoningOutputTokens={} textInputTokens={} imageInputTokens={}",
                surveyId,
                surveyCode,
                clientName,
                clientModel,
                usage.inputTokens(),
                usage.outputTokens(),
                usage.totalTokens(),
                usage.cachedInputTokens(),
                usage.reasoningOutputTokens(),
                usage.textInputTokens(),
                usage.imageInputTokens()
        );
    }

    private String narrativeClientName() {
        Class<?> clientClass = narrativeClient.getClass();
        return clientClass.getSimpleName();
    }

    private String narrativeClientModel() {
        return narrativeClient.modelName();
    }
}
