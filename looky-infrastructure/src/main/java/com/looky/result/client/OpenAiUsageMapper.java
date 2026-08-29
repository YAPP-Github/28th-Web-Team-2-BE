package com.looky.result.client;

import com.looky.result.application.ResultAiUsage;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

final class OpenAiUsageMapper {

    private OpenAiUsageMapper() {
    }

    static ResultAiUsage fromResponse(Object response) {
        Object usage = value(response, "usage");
        if (usage == null) {
            return null;
        }
        Object inputTokensDetails = value(usage, "inputTokensDetails");
        Object outputTokensDetails = value(usage, "outputTokensDetails");
        return new ResultAiUsage(
                longValue(value(usage, "inputTokens")),
                longValue(value(usage, "outputTokens")),
                longValue(value(usage, "totalTokens")),
                longValue(value(inputTokensDetails, "cachedTokens")),
                longValue(value(outputTokensDetails, "reasoningTokens")),
                null,
                null
        );
    }

    private static Object value(Object target, String methodName) {
        if (target == null) {
            return null;
        }
        try {
            Method method = target.getClass().getMethod(methodName);
            method.setAccessible(true);
            return unwrap(method.invoke(target));
        } catch (ReflectiveOperationException exception) {
            return null;
        }
    }

    private static Object unwrap(Object value) {
        if (value instanceof Optional<?> optional) {
            return optional.orElse(null);
        }
        if (value instanceof OptionalLong optionalLong) {
            if (optionalLong.isEmpty()) {
                return null;
            }
            return optionalLong.getAsLong();
        }
        if (value instanceof OptionalInt optionalInt) {
            if (optionalInt.isEmpty()) {
                return null;
            }
            return optionalInt.getAsInt();
        }
        return value;
    }

    private static Long longValue(Object value) {
        Object unwrapped = unwrap(value);
        if (unwrapped instanceof Number number) {
            return number.longValue();
        }
        return null;
    }
}
