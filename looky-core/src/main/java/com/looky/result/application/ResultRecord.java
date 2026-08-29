package com.looky.result.application;

import java.util.List;

public record ResultRecord(
        Long id,
        Long surveyId,
        ResultOverviewRecord overview,
        ResultQuadrants quadrants
) {
    public ResultRecord(Long id, Long surveyId, List<ResultQuadrantRecord> quadrants) {
        this(id, surveyId, null, new ResultQuadrants(quadrants));
    }

    public ResultRecord(
            Long id,
            Long surveyId,
            ResultOverviewRecord overview,
            List<ResultQuadrantRecord> quadrants
    ) {
        this(id, surveyId, overview, new ResultQuadrants(quadrants));
    }
}
