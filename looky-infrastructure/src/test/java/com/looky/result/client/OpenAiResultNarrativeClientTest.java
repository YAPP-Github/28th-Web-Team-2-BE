package com.looky.result.client;

import com.looky.result.domain.ResultQuadrantType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenAiResultNarrativeClientTest {

    @Test
    void convertsStructuredModelOutputToNarrativeForEveryAnswerAndQuadrant() {
        var output = new OpenAiResultNarrativeClient.OpenAiNarrativeOutput();
        output.answerAdjectives = List.of(
                answer(11L, List.of("호기심 많은", "유연한")),
                answer(12L, List.of("성실한"))
        );
        output.overall = overview();
        output.quadrants = quadrants();

        var narrative = OpenAiResultNarrativeClient.toResultNarrative(output, List.of(11L, 12L));

        assertEquals(List.of("호기심 많은", "유연한"), narrative.adjectivesBySubmissionAnswerId().get(11L));
        assertEquals("마음을 잘 여는 사람", narrative.overview().keyword());
        assertEquals("대화를 자연스럽게 여는 온도", narrative.overview().analysisTitle());
        assertEquals("타인이 먼저 발견하는 강점", narrative.quadrants().get(ResultQuadrantType.BLIND).interpretation());
        assertEquals("세상을 여는", narrative.quadrants().get(ResultQuadrantType.OPEN).oneLineDefinition());
        assertEquals("편안한 순간", narrative.quadrants().get(ResultQuadrantType.UNKNOWN).image().situationEmotion());
        assertEquals(List.of("탐험 실험 다 좋아 인간", "새로운 거? 무조건 해봐야지"), narrative.quadrants().get(ResultQuadrantType.OPEN).adjectiveKeywords());
    }

    @Test
    void throwsWhenQuadrantAdjectiveKeywordsAreNotExactlyTwo() {
        var output = new OpenAiResultNarrativeClient.OpenAiNarrativeOutput();
        output.answerAdjectives = List.of(answer(11L, List.of("호기심 많은")));
        output.overall = overview();
        output.quadrants = quadrants();
        output.quadrants.open.adjectiveKeywords = List.of("태그 하나");

        assertThrows(IllegalArgumentException.class, () -> OpenAiResultNarrativeClient.toResultNarrative(output, List.of(11L)));
    }

    @Test
    void throwsWhenAnswerCoverageMissesSubmissionAnswerId() {
        var output = new OpenAiResultNarrativeClient.OpenAiNarrativeOutput();
        output.answerAdjectives = List.of(answer(11L, List.of("호기심 많은")));
        output.overall = overview();
        output.quadrants = quadrants();

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> OpenAiResultNarrativeClient.toResultNarrative(output, List.of(11L, 12L))
        );

        assertTrue(exception.getMessage().contains("missingAnswerIds=[12]"));
        assertTrue(exception.getMessage().contains("unexpectedAnswerIds=[]"));
    }

    @Test
    void throwsWhenAnswerCoverageContainsUnexpectedSubmissionAnswerId() {
        var output = new OpenAiResultNarrativeClient.OpenAiNarrativeOutput();
        output.answerAdjectives = List.of(
                answer(11L, List.of("호기심 많은")),
                answer(99L, List.of("유연한"))
        );
        output.overall = overview();
        output.quadrants = quadrants();

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> OpenAiResultNarrativeClient.toResultNarrative(output, List.of(11L, 12L))
        );

        assertTrue(exception.getMessage().contains("missingAnswerIds=[12]"));
        assertTrue(exception.getMessage().contains("unexpectedAnswerIds=[99]"));
    }

    @Test
    void throwsWhenSubmissionAnswerIdAppearsMoreThanOnce() {
        var output = new OpenAiResultNarrativeClient.OpenAiNarrativeOutput();
        output.answerAdjectives = List.of(
                answer(11L, List.of("호기심 많은")),
                answer(11L, List.of("유연한"))
        );
        output.overall = overview();
        output.quadrants = quadrants();

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> OpenAiResultNarrativeClient.toResultNarrative(output, List.of(11L))
        );

        assertEquals("OpenAI narrative contains duplicate answer adjectives", exception.getMessage());
    }

    @Test
    void throwsWithAnswerIndexAndIdWhenAdjectiveRecordContainsBlankValue() {
        var output = new OpenAiResultNarrativeClient.OpenAiNarrativeOutput();
        output.answerAdjectives = List.of(
                answer(11L, List.of("호기심 많은")),
                answer(12L, List.of(" "))
        );
        output.overall = overview();
        output.quadrants = quadrants();

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> OpenAiResultNarrativeClient.toResultNarrative(output, List.of(11L, 12L))
        );

        assertEquals(
                "OpenAI narrative contains an invalid adjective record: index=1, submissionAnswerId=12, reason=adjectives contains blank value",
                exception.getMessage()
        );
    }

    @Test
    void throwsWhenQuadrantOneLineDefinitionIsBlank() {
        var output = new OpenAiResultNarrativeClient.OpenAiNarrativeOutput();
        output.answerAdjectives = List.of(answer(11L, List.of("호기심 많은")));
        output.overall = overview();
        output.quadrants = quadrants();
        output.quadrants.open.oneLineDefinition = " ";

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> OpenAiResultNarrativeClient.toResultNarrative(output, List.of(11L))
        );

        assertEquals("OpenAI narrative contains an invalid OPEN.oneLineDefinition", exception.getMessage());
    }

    @Test
    void throwsWhenQuadrantImageIsIncomplete() {
        var output = new OpenAiResultNarrativeClient.OpenAiNarrativeOutput();
        output.answerAdjectives = List.of(answer(11L, List.of("호기심 많은")));
        output.overall = overview();
        output.quadrants = quadrants();
        output.quadrants.open.image.pose = " ";

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> OpenAiResultNarrativeClient.toResultNarrative(output, List.of(11L))
        );

        assertEquals("OpenAI narrative contains an incomplete OPEN.image", exception.getMessage());
    }

    @Test
    void throwsWhenTipDoesNotHaveExactlyThreeLines() {
        var output = new OpenAiResultNarrativeClient.OpenAiNarrativeOutput();
        output.answerAdjectives = List.of(answer(11L, List.of("호기심 많은")));
        output.overall = overview();
        output.overall.tip = """
                첫 줄입니다.
                둘째 줄입니다.""";
        output.quadrants = quadrants();

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> OpenAiResultNarrativeClient.toResultNarrative(output, List.of(11L))
        );

        assertTrue(exception.getMessage().contains("overall.tip lineCount"));
    }

    @Test
    void mapsResponseUsageToCommonUsage() throws Exception {
        Class<?> mapperClass = Class.forName("com.looky.result.client.OpenAiUsageMapper");
        var method = mapperClass.getDeclaredMethod("fromResponse", Object.class);
        method.setAccessible(true);

        Object usage = method.invoke(null, new FakeOpenAiResponse(new FakeOpenAiUsage(
                12L,
                34L,
                46L,
                new FakeInputTokensDetails(5L),
                new FakeOutputTokensDetails(7L)
        )));

        assertUsage(usage, 12L, 34L, 46L, 5L, 7L, null, null);
    }

    private static OpenAiResultNarrativeClient.OverallNarrative overview() {
        var overview = new OpenAiResultNarrativeClient.OverallNarrative();
        overview.keyword = "마음을 잘 여는 사람";
        overview.analysisTitle = "대화를 자연스럽게 여는 온도";
        overview.analysisBody = "낯선 모임에서도 \"먼저 같이 해볼게요\" 하고 자연스럽게 말을 꺼냅니다. 주변 사람들도 금세 긴장을 풀고 반응이 부드러워집니다. 끝나고 나면 편안한 인상으로 기억됩니다.";
        overview.tip = """
                분위기를 먼저 풀다 보면 내 속도를 놓칠 때가 있어요.
                한 박자 쉬며 "제가 먼저 정리해볼게요"라고 말해보세요.
                대화의 온도는 유지되면서도 흐름이 더 안정적으로 돌아올 거예요""";
        return overview;
    }

    private static OpenAiResultNarrativeClient.AnswerAdjectives answer(Long submissionAnswerId, List<String> adjectives) {
        var answer = new OpenAiResultNarrativeClient.AnswerAdjectives();
        answer.submissionAnswerId = submissionAnswerId;
        answer.adjectives = adjectives;
        return answer;
    }

    private static OpenAiResultNarrativeClient.Quadrants quadrants() {
        var quadrants = new OpenAiResultNarrativeClient.Quadrants();
        quadrants.open = quadrant("탐험가", "세상을 여는", "서로 알고 있는 강점");
        quadrants.blind = quadrant("관찰자", "가만히 살피는", "타인이 먼저 발견하는 강점");
        quadrants.hidden = quadrant("사색가", "혼자 깊어지는", "나만 알고 있는 내면");
        quadrants.unknown = quadrant("개척자", "새 판을 여는", "아직 발견되지 않은 가능성");
        return quadrants;
    }

    private static OpenAiResultNarrativeClient.QuadrantNarrative quadrant(String definitionKeyword, String oneLineDefinition, String interpretation) {
        var quadrant = new OpenAiResultNarrativeClient.QuadrantNarrative();
        quadrant.definitionKeyword = definitionKeyword;
        quadrant.oneLineDefinition = oneLineDefinition;
        quadrant.adjectiveKeywords = List.of("탐험 실험 다 좋아 인간", "새로운 거? 무조건 해봐야지");
        quadrant.interpretation = interpretation;
        quadrant.image = image();
        return quadrant;
    }

    private static OpenAiResultNarrativeClient.ImagePrompt image() {
        var image = new OpenAiResultNarrativeClient.ImagePrompt();
        image.situationEmotion = "편안한 순간";
        image.gaze = "정면을 바라봄";
        image.pose = "앉은 자세";
        image.props = "작은 소품 1";
        image.background = "단순한 배경";
        image.lightingTone = "따뜻한 조명";
        return image;
    }

    public static final class FakeOpenAiResponse {
        private final FakeOpenAiUsage usage;

        private FakeOpenAiResponse(FakeOpenAiUsage usage) {
            this.usage = usage;
        }

        public Optional<FakeOpenAiUsage> usage() {
            return Optional.ofNullable(usage);
        }
    }

    public static final class FakeOpenAiUsage {
        private final Long inputTokens;
        private final Long outputTokens;
        private final Long totalTokens;
        private final FakeInputTokensDetails inputTokensDetails;
        private final FakeOutputTokensDetails outputTokensDetails;

        private FakeOpenAiUsage(
                Long inputTokens,
                Long outputTokens,
                Long totalTokens,
                FakeInputTokensDetails inputTokensDetails,
                FakeOutputTokensDetails outputTokensDetails
        ) {
            this.inputTokens = inputTokens;
            this.outputTokens = outputTokens;
            this.totalTokens = totalTokens;
            this.inputTokensDetails = inputTokensDetails;
            this.outputTokensDetails = outputTokensDetails;
        }

        public Long inputTokens() {
            return inputTokens;
        }

        public Long outputTokens() {
            return outputTokens;
        }

        public Long totalTokens() {
            return totalTokens;
        }

        public Optional<FakeInputTokensDetails> inputTokensDetails() {
            return Optional.ofNullable(inputTokensDetails);
        }

        public Optional<FakeOutputTokensDetails> outputTokensDetails() {
            return Optional.ofNullable(outputTokensDetails);
        }
    }

    public record FakeInputTokensDetails(Long cachedTokens) {
    }

    public record FakeOutputTokensDetails(Long reasoningTokens) {
    }

    private static void assertUsage(
            Object usage,
            Long inputTokens,
            Long outputTokens,
            Long totalTokens,
            Long cachedInputTokens,
            Long reasoningOutputTokens,
            Long textInputTokens,
            Long imageInputTokens
    ) throws Exception {
        assertEquals(inputTokens, usage.getClass().getMethod("inputTokens").invoke(usage));
        assertEquals(outputTokens, usage.getClass().getMethod("outputTokens").invoke(usage));
        assertEquals(totalTokens, usage.getClass().getMethod("totalTokens").invoke(usage));
        assertEquals(cachedInputTokens, usage.getClass().getMethod("cachedInputTokens").invoke(usage));
        assertEquals(reasoningOutputTokens, usage.getClass().getMethod("reasoningOutputTokens").invoke(usage));
        assertEquals(textInputTokens, usage.getClass().getMethod("textInputTokens").invoke(usage));
        assertEquals(imageInputTokens, usage.getClass().getMethod("imageInputTokens").invoke(usage));
    }
}
