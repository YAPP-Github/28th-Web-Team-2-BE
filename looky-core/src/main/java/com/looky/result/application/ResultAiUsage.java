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
}
