package com.looky.result.application;

import com.looky.result.domain.ResultQuadrantType;
import com.looky.result.domain.QuadrantWorkStatus;

import java.util.List;

public record ResultQuadrantRecord(
        ResultQuadrantType quadrantType,
        String imageUrl,
        String interpretation,
        ResultQuadrantImage image,
        String s3ObjectKey,
        String selectedVariantKey,
        QuadrantWorkStatus workStatus,
        int attemptCount,
        String definitionKeyword,
        String oneLineDefinition,
        List<String> adjectiveKeywords
) {
    public ResultQuadrantRecord(
            ResultQuadrantType quadrantType,
            String imageUrl,
            String interpretation,
            ResultQuadrantImage image,
            String s3ObjectKey,
            String selectedVariantKey,
            QuadrantWorkStatus workStatus,
            int attemptCount,
            String definitionKeyword,
            List<String> adjectiveKeywords
    ) {
        this(quadrantType, imageUrl, interpretation, image, s3ObjectKey, selectedVariantKey, workStatus, attemptCount, definitionKeyword, null, adjectiveKeywords);
    }

    public ResultQuadrantRecord(
            ResultQuadrantType quadrantType,
            String imageUrl,
            String interpretation,
            ResultQuadrantImage image,
            String s3ObjectKey,
            String selectedVariantKey,
            QuadrantWorkStatus workStatus,
            int attemptCount
    ) {
        this(quadrantType, imageUrl, interpretation, image, s3ObjectKey, selectedVariantKey, workStatus, attemptCount, null, null, List.of());
    }

    public ResultQuadrantRecord(ResultQuadrantType quadrantType, String imageUrl) {
        this(quadrantType, imageUrl, null, null, null, null, QuadrantWorkStatus.IMAGE_READY, 0, null, null, List.of());
    }

    public ResultQuadrantRecord(ResultQuadrantType quadrantType, String imageUrl, String interpretation, String s3ObjectKey) {
        this(quadrantType, imageUrl, interpretation, null, s3ObjectKey, null, QuadrantWorkStatus.IMAGE_READY, 0, null, null, List.of());
    }
}
