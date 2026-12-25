package com.interviewcoach.common.error;

import com.interviewcoach.common.logging.CorrelationIdFilter;
import jakarta.validation.ConstraintViolationException;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException ex) {
        return build(ex.getCode(), ex.getMessage(), ex.getFieldErrors());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(error.getField(), safeMessage(error.getDefaultMessage(), "Invalid value"));
        }
        return build(ErrorCode.VALIDATION_ERROR, "Request validation failed.", fieldErrors);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(ConstraintViolationException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ex.getConstraintViolations().forEach(violation ->
                fieldErrors.putIfAbsent(violation.getPropertyPath().toString(), safeMessage(violation.getMessage(), "Invalid value"))
        );
        return build(ErrorCode.VALIDATION_ERROR, "Request validation failed.", fieldErrors);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponse> handleMalformedRequest(Exception ex) {
        return build(ErrorCode.MALFORMED_REQUEST, "Malformed request payload or parameter.", Map.of());
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ErrorResponse> handleMissingHeader(MissingRequestHeaderException ex) {
        return build(ErrorCode.MISSING_HEADER, "Required header is missing: " + ex.getHeaderName(), Map.of());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUploadSize(MaxUploadSizeExceededException ex) {
        return build(ErrorCode.PAYLOAD_TOO_LARGE, "Uploaded file exceeds the maximum allowed size.", Map.of());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex) {
        return build(ErrorCode.FORBIDDEN, "You do not have permission to perform this action.", Map.of());
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ErrorResponse> handleNotFound(Exception ex) {
        return build(ErrorCode.NOT_FOUND, "The requested resource was not found.", Map.of());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
        return build(ErrorCode.METHOD_NOT_ALLOWED, "HTTP method is not allowed for this endpoint.", Map.of());
    }

    @ExceptionHandler(ErrorResponseException.class)
    public ResponseEntity<ErrorResponse> handleSpringError(ErrorResponseException ex) {
        int statusValue = ex.getStatusCode().value();
        ErrorCode code = statusValue == 404 ? ErrorCode.NOT_FOUND
                : statusValue == 403 ? ErrorCode.FORBIDDEN
                : statusValue == 401 ? ErrorCode.UNAUTHORIZED
                : statusValue >= 500 ? ErrorCode.INTERNAL_ERROR
                : ErrorCode.MALFORMED_REQUEST;
        String message = code == ErrorCode.INTERNAL_ERROR ? "An unexpected error occurred." : ex.getBody().getTitle();
        return build(code, safeMessage(message, "Request failed."), Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        // Log class name only to avoid accidentally printing PII from exception messages.
        log.error("Unhandled exception type={}", ex.getClass().getName(), ex);
        return build(ErrorCode.INTERNAL_ERROR, "An unexpected error occurred.", Map.of());
    }

    private ResponseEntity<ErrorResponse> build(ErrorCode code, String message, Map<String, String> fieldErrors) {
        String traceId = MDC.get(CorrelationIdFilter.MDC_TRACE_ID);
        ErrorResponse body = ErrorResponse.of(code, message, traceId, fieldErrors, clock.instant());
        return ResponseEntity.status(code.status()).body(body);
    }

    private static String safeMessage(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value;
    }
}
