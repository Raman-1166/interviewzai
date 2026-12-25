package com.hrroundtrainer.ai;

/**
 * Raised when the AI provider fails or sends a response that fails validation.
 * The API turns this into HTTP 502 and saves no attempt.
 */
public class AiProviderException extends RuntimeException {

    public static final String PROVIDER_ERROR = "AI_PROVIDER_ERROR";
    public static final String INVALID_RESPONSE = "AI_INVALID_RESPONSE";

    private final String code;

    public AiProviderException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
