package com.looky.result.persistence;

import com.looky.result.application.ResultNarrative;
import com.looky.result.application.ResultQuadrantImage;
import com.looky.result.domain.QuadrantWorkStatus;
import com.looky.result.domain.ResultQuadrantType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ResultQuadrantJpaEntityTest {

    @Test
    void narrativeDraftStartsReadyForImageGenerationWithoutAnImage() {
        var quadrant = draft(ResultQuadrantType.BLIND);

        assertEquals(QuadrantWorkStatus.NARRATIVE_READY, quadrant.getWorkStatus());
        assertEquals("타인이 먼저 발견하는 강점", quadrant.getInterpretation());
        assertEquals("가만히 살피는", quadrant.getOneLineDefinition());
        assertEquals("나른한 오후의 편안한 순간", quadrant.getImage().situationEmotion());
        assertNull(quadrant.getImageUrl());
        assertNull(quadrant.getS3ObjectKey());
    }

    @Test
    void failedImageWorkIncrementsOnlyThatQuadrantsAttemptCount() {
        var quadrant = draft(ResultQuadrantType.BLIND);

        quadrant.failImage("image generation failed");

        assertEquals(QuadrantWorkStatus.FAILED, quadrant.getWorkStatus());
        assertEquals(1, quadrant.getAttemptCount());
        assertEquals("image generation failed", quadrant.getFailureReason());
    }

    @Test
    void completeImageStoresS3ObjectKey() {
        var quadrant = draft(ResultQuadrantType.OPEN);

        quadrant.completeImage(null, "surveys/code/results/OPEN.png", null);

        assertEquals("surveys/code/results/OPEN.png", quadrant.getS3ObjectKey());
        assertEquals(QuadrantWorkStatus.IMAGE_READY, quadrant.getWorkStatus());
    }

    private static ResultQuadrantJpaEntity draft(ResultQuadrantType type) {
        return new ResultQuadrantJpaEntity(null, type, new ResultNarrative.QuadrantNarrative(
                "관찰자",
                "가만히 살피는",
                List.of("사람 잘 챙기기 1순위", "분위기 메이커"),
                "타인이 먼저 발견하는 강점",
                new ResultQuadrantImage("나른한 오후의 편안한 순간", "정면을 바라봄", "앉은 자세", "작은 소품 1", "단순한 배경", "따뜻한 조명")
        ));
    }
}
