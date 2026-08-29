package com.looky.result.application;

public record ResultAiUsage(
        Long inputTokens,
        Long outputTokens,
        Long totalTokens,
        Long cachedInputTokens,
        Long reasoningOutputTokens,
        Long textInputTokens,
        Long imageInputTokens
) {

    private static final ResultAiUsage EMPTY = new ResultAiUsage(
            null,
            null,
            null,
            null,
            null,
            null,
            null
    );

    public static ResultAiUsage orEmpty(ResultAiUsage usage) {
        if (usage != null) {
            return usage;
        }
        return EMPTY;
    }
}
