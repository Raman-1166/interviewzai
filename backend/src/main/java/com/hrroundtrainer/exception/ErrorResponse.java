package com.hrroundtrainer.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

/**
 * One error shape for all API errors.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ErrorResponse(
        Instant timestamp,
        int status,
        String code,
        String message,
        Map<String, String> fieldErrors
) {

    public static ErrorResponse of(int status, String code, String message) {
        return new ErrorResponse(Instant.now(), status, code, message, Map.of());
    }

    public static ErrorResponse validation(int status, String message, Map<String, String> fieldErrors) {
        return new ErrorResponse(Instant.now(), status, "VALIDATION_ERROR", message, fieldErrors);
    }
}
