package com.looky.result.application;

import com.looky.result.domain.QuadrantWorkStatus;
import com.looky.result.domain.ResultQuadrantType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResultQuadrantsTest {

    @Test
    void ownsImageWorkRulesAndQuadrantLookup() {
        ResultQuadrantRecord ready = quadrant(ResultQuadrantType.OPEN, QuadrantWorkStatus.IMAGE_READY, 0);
        ResultQuadrantRecord narrativeReady = quadrant(
                ResultQuadrantType.BLIND,
                QuadrantWorkStatus.NARRATIVE_READY,
                0
        );
        ResultQuadrantRecord retryable = quadrant(ResultQuadrantType.HIDDEN, QuadrantWorkStatus.FAILED, 1);
        ResultQuadrantRecord exhausted = quadrant(ResultQuadrantType.UNKNOWN, QuadrantWorkStatus.FAILED, 3);
        ResultQuadrants quadrants = new ResultQuadrants(List.of(ready, narrativeReady, retryable, exhausted));
        Optional<ResultQuadrantRecord> found = quadrants.find(ResultQuadrantType.HIDDEN);
        ResultQuadrants sameQuadrants = new ResultQuadrants(List.of(ready, narrativeReady, retryable, exhausted));

        assertEquals(retryable, found.orElseThrow());
        assertEquals(sameQuadrants, quadrants);
        assertEquals(List.of(narrativeReady, retryable), quadrants.imageWorkCandidates(3));
        assertTrue(quadrants.hasFailed());
        assertTrue(quadrants.hasExhaustedRetries(3));
        assertFalse(quadrants.allImagesReady());
    }

    private static ResultQuadrantRecord quadrant(
            ResultQuadrantType type,
            QuadrantWorkStatus status,
            int attemptCount
    ) {
        return new ResultQuadrantRecord(type, null, null, null, null, null, status, attemptCount);
    }
}
