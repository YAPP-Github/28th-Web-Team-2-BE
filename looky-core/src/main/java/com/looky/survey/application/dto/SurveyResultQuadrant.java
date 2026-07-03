package com.looky.survey.application.dto;

import java.util.List;

public record SurveyResultQuadrant(
        String definitionKeyword,
        String oneLineDefinition,
        List<String> adjectiveKeywords,
        String interpretation,
        String imageUrl
) {
}
