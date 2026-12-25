package com.interviewcoach.common.error;

import java.time.Instant;
import java.util.Map;

public record ErrorResponse(
        Instant timestamp,
        int status,
        String code,
        String message,
        String traceId,
        Map<String, String> fieldErrors
) {
    public static ErrorResponse of(ErrorCode code, String message, String traceId, Map<String, String> fieldErrors, Instant now) {
        Map<String, String> safeFields = (fieldErrors == null || fieldErrors.isEmpty()) ? null : fieldErrors;
        return new ErrorResponse(
                now,
                code.status().value(),
                code.name(),
                message,
                traceId,
                safeFields
        );
    }
}
