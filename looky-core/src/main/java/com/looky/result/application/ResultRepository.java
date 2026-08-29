package com.looky.result.application;

import com.looky.result.domain.ResultQuadrantType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface ResultRepository {
    Optional<ResultRecord> findBySurveyId(Long surveyId);

    boolean existsBySurveyId(Long surveyId);

    boolean hasNarrative(Long surveyId);

    default List<ResultQuadrantRecord> findImageWorkCandidates(Long surveyId, int maxAttempts) {
        Optional<ResultRecord> result = findBySurveyId(surveyId);
        if (result.isEmpty()) {
            return List.of();
        }
        ResultRecord record = result.orElseThrow();
        ResultQuadrants quadrants = record.quadrants();
        return quadrants.imageWorkCandidates(maxAttempts);
    }

    void markQuadrantImageReady(Long surveyId, ResultQuadrantType quadrantType, String s3ObjectKey, String selectedVariantKey);

    void markQuadrantImageFailed(Long surveyId, ResultQuadrantType quadrantType, String failureReason);

    void saveNarrative(
            Long surveyId,
            List<ResultAnswerAdjectiveRecord> answers,
            ResultNarrative narrative,
            OffsetDateTime now
    );

    /**
     * Persist result quadrants and mark the survey READY atomically.
     */
    void saveReadyResult(Long surveyId, List<ResultQuadrantRecord> quadrants, OffsetDateTime now);
}
