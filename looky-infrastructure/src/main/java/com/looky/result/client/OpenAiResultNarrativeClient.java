package com.looky.result.client;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.looky.result.application.ResultAnswerAdjectiveRecord;
import com.looky.result.application.ResultNarrative;
import com.looky.result.application.ResultNarrativeClient;
import com.looky.result.application.ResultNarrativeGeneration;
import com.looky.result.application.ResultPromptTemplates;
import com.looky.result.application.ResultQuadrantImage;
import com.looky.result.domain.ResultQuadrantType;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.models.responses.StructuredResponseCreateParams;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
@Profile("!test & !local")
public class OpenAiResultNarrativeClient implements ResultNarrativeClient {

    private static final int TIP_LINE_COUNT = 3;

    private final String narrativeModel;

    public OpenAiResultNarrativeClient(@Value("${looky.result-generation.narrative-model}") String narrativeModel) {
        this.narrativeModel = narrativeModel;
    }

    @Override
    public ResultNarrativeGeneration generate(List<ResultAnswerAdjectiveRecord> answers) {
        var response = OpenAIOkHttpClient.fromEnv().responses().create(
                StructuredResponseCreateParams.<OpenAiNarrativeOutput>builder()
                .model(narrativeModel)
                .instructions(ResultPromptTemplates.NARRATIVE_INSTRUCTIONS)
                .input(ResultPromptTemplates.composeNarrativeInput(answers))
                .text(OpenAiNarrativeOutput.class)
                .build()
        );
        OpenAiNarrativeOutput output = response.output().stream()
                .flatMap(item -> item.message().stream())
                .flatMap(message -> message.content().stream())
                .flatMap(content -> content.outputText().stream())
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("OpenAI narrative response is missing structured output"));
        ResultNarrative narrative = toResultNarrative(output, answers.stream().map(ResultAnswerAdjectiveRecord::submissionAnswerId).toList());
        return new ResultNarrativeGeneration(narrative, OpenAiUsageMapper.fromResponse(response));
    }

    @Override
    public String modelName() {
        return narrativeModel;
    }

    static ResultNarrative toResultNarrative(OpenAiNarrativeOutput output, List<Long> expectedAnswerIds) {
        if (output == null || output.overall == null || output.answerAdjectives == null || output.quadrants == null) {
            throw new IllegalArgumentException("OpenAI narrative response is incomplete");
        }
        validateOverview(output.overall);

        Map<Long, List<String>> adjectivesByAnswerId = new LinkedHashMap<>();
        for (int index = 0; index < output.answerAdjectives.size(); index++) {
            AnswerAdjectives answer = output.answerAdjectives.get(index);
            if (answer == null) {
                throw new IllegalArgumentException("OpenAI narrative contains an invalid adjective record: index=%s, reason=record is null".formatted(index));
            }
            if (answer.submissionAnswerId == null) {
                throw new IllegalArgumentException("OpenAI narrative contains an invalid adjective record: index=%s, reason=submissionAnswerId is missing".formatted(index));
            }
            if (answer.adjectives == null) {
                throw new IllegalArgumentException("OpenAI narrative contains an invalid adjective record: index=%s, submissionAnswerId=%s, reason=adjectives is missing".formatted(index, answer.submissionAnswerId));
            }
            if (answer.adjectives.isEmpty()) {
                throw new IllegalArgumentException("OpenAI narrative contains an invalid adjective record: index=%s, submissionAnswerId=%s, reason=adjectives is empty".formatted(index, answer.submissionAnswerId));
            }
            if (answer.adjectives.stream().anyMatch(OpenAiResultNarrativeClient::isBlank)) {
                throw new IllegalArgumentException("OpenAI narrative contains an invalid adjective record: index=%s, submissionAnswerId=%s, reason=adjectives contains blank value".formatted(index, answer.submissionAnswerId));
            }
            if (adjectivesByAnswerId.put(answer.submissionAnswerId, List.copyOf(answer.adjectives)) != null) {
                throw new IllegalArgumentException("OpenAI narrative contains duplicate answer adjectives");
            }
        }
        validateAnswerCoverage(adjectivesByAnswerId, expectedAnswerIds);

        Map<ResultQuadrantType, ResultNarrative.QuadrantNarrative> quadrants = new EnumMap<>(ResultQuadrantType.class);
        putQuadrant(quadrants, ResultQuadrantType.OPEN, output.quadrants.open);
        putQuadrant(quadrants, ResultQuadrantType.BLIND, output.quadrants.blind);
        putQuadrant(quadrants, ResultQuadrantType.HIDDEN, output.quadrants.hidden);
        putQuadrant(quadrants, ResultQuadrantType.UNKNOWN, output.quadrants.unknown);
        return new ResultNarrative(
                new ResultNarrative.Overview(
                        output.overall.keyword,
                        output.overall.analysisTitle,
                        output.overall.analysisBody,
                        output.overall.tip
                ),
                Map.copyOf(adjectivesByAnswerId),
                Map.copyOf(quadrants)
        );
    }

    private static void validateOverview(OverallNarrative overall) {
        if (isBlank(overall.keyword)) {
            throw new IllegalArgumentException("OpenAI narrative contains an invalid overall.keyword");
        }
        if (isBlank(overall.analysisTitle)) {
            throw new IllegalArgumentException("OpenAI narrative contains an invalid overall.analysisTitle");
        }
        if (isBlank(overall.analysisBody)) {
            throw new IllegalArgumentException("OpenAI narrative contains an invalid overall.analysisBody");
        }
        if (isBlank(overall.tip)) {
            throw new IllegalArgumentException("OpenAI narrative contains an invalid overall.tip");
        }
        if (overall.tip.contains("\r")) {
            throw new IllegalArgumentException("OpenAI narrative contains an invalid overall.tip line separator");
        }
        String[] tipLines = overall.tip.split("\n", -1);
        if (tipLines.length != TIP_LINE_COUNT || java.util.Arrays.stream(tipLines).anyMatch(OpenAiResultNarrativeClient::isBlank)) {
            throw new IllegalArgumentException(
                    "OpenAI narrative contains an invalid overall.tip lineCount: actualLineCount=%s, expectedLineCount=%s"
                            .formatted(tipLines.length, TIP_LINE_COUNT)
            );
        }
    }

    private static void putQuadrant(Map<ResultQuadrantType, ResultNarrative.QuadrantNarrative> quadrants, ResultQuadrantType type, QuadrantNarrative quadrant) {
        validateQuadrant(type, quadrant);
        quadrants.put(type, new ResultNarrative.QuadrantNarrative(
                quadrant.definitionKeyword,
                quadrant.oneLineDefinition,
                List.copyOf(quadrant.adjectiveKeywords),
                quadrant.interpretation,
                new ResultQuadrantImage(
                        quadrant.image.situationEmotion,
                        quadrant.image.gaze,
                        quadrant.image.pose,
                        quadrant.image.props,
                        quadrant.image.background,
                        quadrant.image.lightingTone
                )
        ));
    }

    private static void validateQuadrant(ResultQuadrantType type, QuadrantNarrative quadrant) {
        if (quadrant == null) {
            throw new IllegalArgumentException("OpenAI narrative contains a missing " + type + " quadrant");
        }
        if (isBlank(quadrant.definitionKeyword)) {
            throw new IllegalArgumentException("OpenAI narrative contains an invalid %s.definitionKeyword".formatted(type));
        }
        if (isBlank(quadrant.oneLineDefinition)) {
            throw new IllegalArgumentException("OpenAI narrative contains an invalid %s.oneLineDefinition".formatted(type));
        }
        if (quadrant.adjectiveKeywords == null || quadrant.adjectiveKeywords.size() != 2
                || quadrant.adjectiveKeywords.stream().anyMatch(OpenAiResultNarrativeClient::isBlank)) {
            throw new IllegalArgumentException("OpenAI narrative contains an invalid %s.adjectiveKeywords".formatted(type));
        }
        if (isBlank(quadrant.interpretation)) {
            throw new IllegalArgumentException("OpenAI narrative contains an invalid %s.interpretation".formatted(type));
        }
        validateImage(type, quadrant.image);
    }

    private static void validateImage(ResultQuadrantType type, ImagePrompt image) {
        if (image == null) {
            throw new IllegalArgumentException("OpenAI narrative contains a missing %s.image".formatted(type));
        }
        if (isBlank(image.situationEmotion)
                || isBlank(image.gaze)
                || isBlank(image.pose)
                || isBlank(image.props)
                || isBlank(image.background)
                || isBlank(image.lightingTone)) {
            throw new IllegalArgumentException("OpenAI narrative contains an incomplete %s.image".formatted(type));
        }
    }

    private static void validateAnswerCoverage(Map<Long, List<String>> adjectivesByAnswerId, List<Long> expectedAnswerIds) {
        List<Long> expectedIds = List.copyOf(new LinkedHashSet<>(expectedAnswerIds));
        List<Long> actualIds = List.copyOf(adjectivesByAnswerId.keySet());
        Set<Long> expectedIdSet = Set.copyOf(expectedIds);
        Set<Long> actualIdSet = Set.copyOf(actualIds);
        List<Long> missingIds = expectedIds.stream()
                .filter(expectedId -> !actualIdSet.contains(expectedId))
                .toList();
        List<Long> unexpectedIds = actualIds.stream()
                .filter(actualId -> !expectedIdSet.contains(actualId))
                .toList();
        if (!missingIds.isEmpty() || !unexpectedIds.isEmpty()) {
            throw new IllegalArgumentException(
                    "OpenAI narrative does not cover every answer: expectedAnswerIds=%s, actualAnswerIds=%s, missingAnswerIds=%s, unexpectedAnswerIds=%s"
                            .formatted(expectedIds, actualIds, missingIds, unexpectedIds)
            );
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public static class OpenAiNarrativeOutput {
        public OverallNarrative overall;
        public List<AnswerAdjectives> answerAdjectives;
        public Quadrants quadrants;
    }

    public static class OverallNarrative {
        public String keyword;
        public String analysisTitle;
        public String analysisBody;
        public String tip;
    }

    @JsonPropertyOrder({"OPEN", "BLIND", "HIDDEN", "UNKNOWN"})
    public static class Quadrants {
        @JsonProperty("OPEN")
        public QuadrantNarrative open;
        @JsonProperty("BLIND")
        public QuadrantNarrative blind;
        @JsonProperty("HIDDEN")
        public QuadrantNarrative hidden;
        @JsonProperty("UNKNOWN")
        public QuadrantNarrative unknown;
    }

    public static class AnswerAdjectives {
        public Long submissionAnswerId;
        public List<String> adjectives;
    }

    public static class QuadrantNarrative {
        public String definitionKeyword;
        public String oneLineDefinition;
        public List<String> adjectiveKeywords;
        public String interpretation;
        public ImagePrompt image;
    }

    public static class ImagePrompt {
        public String situationEmotion;
        public String gaze;
        public String pose;
        public String props;
        public String background;
        public String lightingTone;
    }
}
