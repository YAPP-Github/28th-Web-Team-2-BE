package com.looky.result.application;

import com.looky.result.domain.QuadrantWorkStatus;
import com.looky.result.domain.ResultQuadrantType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ResultQuadrantRecordTest {

    @Test
    void representsNarrativeReadyQuadrantWork() {
        ResultQuadrantImage image = new ResultQuadrantImage("상황", "시선", "포즈", "소품 1", "배경", "조명");
        ResultQuadrantRecord quadrant = new ResultQuadrantRecord(
                ResultQuadrantType.BLIND,
                null,
                "타인이 먼저 발견하는 강점",
                image,
                null,
                null,
                QuadrantWorkStatus.NARRATIVE_READY,
                0
        );

        assertEquals(image, quadrant.image());
        assertEquals(QuadrantWorkStatus.NARRATIVE_READY, quadrant.workStatus());
        assertEquals(0, quadrant.attemptCount());
    }
}
