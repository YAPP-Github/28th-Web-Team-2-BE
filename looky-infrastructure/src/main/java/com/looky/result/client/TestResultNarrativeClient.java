package com.looky.result.client;

import com.looky.result.application.ResultAnswerAdjectiveRecord;
import com.looky.result.application.ResultNarrative;
import com.looky.result.application.ResultNarrativeClient;
import com.looky.result.application.ResultNarrativeGeneration;
import com.looky.result.application.ResultQuadrantImage;
import com.looky.result.domain.ResultQuadrantType;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
@Profile({"test", "local"})
public class TestResultNarrativeClient implements ResultNarrativeClient {

    @Override
    public ResultNarrativeGeneration generate(List<ResultAnswerAdjectiveRecord> answers) {
        Map<Long, List<String>> adjectives = answers.stream()
                .collect(java.util.stream.Collectors.toMap(ResultAnswerAdjectiveRecord::submissionAnswerId, answer -> List.of("성찰적인")));
        Map<ResultQuadrantType, ResultNarrative.QuadrantNarrative> quadrants = new EnumMap<>(ResultQuadrantType.class);
        for (ResultQuadrantType quadrant : ResultQuadrantType.values()) {
            quadrants.put(quadrant, new ResultNarrative.QuadrantNarrative(
                    quadrant.name() + " 탐험가",
                    "세상을 " + quadrant.name() + " 하게 누비는",
                    List.of("호기심 많은", "새로운 거 좋아"),
                    quadrant.name() + " 사분면을 담담하게 설명하는 본문이에요",
                    new ResultQuadrantImage(
                            quadrant.name() + " 무드의 편안한 순간",
                            "정면을 바라봄",
                            "가만히 앉아 고개를 살짝 기울인 자세",
                            "작은 소품 1",
                            "부드러운 미색 벽 — 큰 면 위주 단순 구성",
                            "따뜻한 오후 햇살, 미색으로 통일"
                    )
            ));
        }
        ResultNarrative narrative = new ResultNarrative(
                new ResultNarrative.Overview(
                        "마음을 잘 여는 사람",
                        "대화를 여는 다정한 기운",
                        "낯선 자리에서도 \"먼저 같이 해볼까요?\" 하고 말을 건넵니다. 주변도 금세 편하게 반응하고 흐름이 부드러워집니다. 끝나고 나면 따뜻한 여운이 오래 남습니다.",
                        "앞장서다 혼자 짐을 다 안을 때가 있어요.\n한 번만 속도 맞춰볼까요? 하고 먼저 물어보세요.\n주변도 더 편하게 움직이고 관계가 오래 따뜻하게 돌아올 거예요."
                ),
                adjectives,
                quadrants
        );
        return new ResultNarrativeGeneration(narrative, null);
    }

    @Override
    public String modelName() {
        return "test-narrative-stub";
    }
}
