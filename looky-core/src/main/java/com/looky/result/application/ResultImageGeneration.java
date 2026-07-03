package com.looky.result.application;

public record ResultImageGeneration(
        byte[] imageBytes,
        ResultAiUsage usage
) {
}
