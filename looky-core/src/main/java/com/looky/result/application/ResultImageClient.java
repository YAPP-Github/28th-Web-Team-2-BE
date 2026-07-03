package com.looky.result.application;

public interface ResultImageClient {
    ResultImageGeneration generate(ResultImageRequest request);

    default String modelName() {
        return getClass().getSimpleName();
    }
}
