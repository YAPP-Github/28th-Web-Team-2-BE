package com.looky.api.survey.dto;

import com.looky.survey.application.dto.SurveyResultResult;
import com.looky.survey.domain.ResultStatus;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

public record SurveyResultResponse(
        String surveyCode,
        ResultStatus resultStatus,
        Map<String, String> quadrantImageUrls,
        Map<String, String> quadrantInterpretations,
        OverallResultResponse overall,
        String overallKeyword,
        String overallAnalysis,
        String actionTip,
        Map<String, QuadrantResultResponse> quadrants
) {
    public static SurveyResultResponse from(SurveyResultResult result) {
        OverallResultResponse overall = OverallResultResponse.from(result.overall());
        String overallKeyword = null;
        String overallAnalysis = null;
        String actionTip = null;
        if (overall != null) {
            overallKeyword = overall.keyword();
            overallAnalysis = overall.analysisBody();
            actionTip = overall.tip();
        }
        return new SurveyResultResponse(
                result.surveyCode(),
                result.resultStatus(),
                result.quadrantImageUrls(),
                result.quadrantInterpretations(),
                overall,
                overallKeyword,
                overallAnalysis,
                actionTip,
                quadrantResponses(result)
        );
    }

    private static Map<String, QuadrantResultResponse> quadrantResponses(SurveyResultResult result) {
        if (result.quadrants() == null) {
            return null;
        }
        return result.quadrants().entrySet().stream()
                .collect(Collectors.collectingAndThen(
                        Collectors.toMap(
                                Map.Entry::getKey,
                                entry -> QuadrantResultResponse.from(entry.getValue()),
                                (left, right) -> left,
                                LinkedHashMap::new
                        ),
                        Collections::unmodifiableMap
                ));
    }
}
