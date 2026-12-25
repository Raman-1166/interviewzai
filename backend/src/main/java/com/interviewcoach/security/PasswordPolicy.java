package com.interviewcoach.security;

import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Modern password validation (length-first passphrase friendly + rejects common weak choices).
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 10;
    public static final int MAX_LENGTH = 128;

    private static final Set<String> COMMON_WEAK = Set.of(
            "password123", "password1234", "1234567890", "qwerty12345",
            "letmein1234", "admin12345", "welcome1234", "iloveyou123"
    );

    private PasswordPolicy() {
    }

    public static void validate(String password) {
        if (password == null || password.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Password is required.",
                    Map.of("password", "Password is required."));
        }
        if (password.length() < MIN_LENGTH || password.length() > MAX_LENGTH) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Password does not meet requirements.",
                    Map.of("password", "Password must be between 10 and 128 characters."));
        }
        if (COMMON_WEAK.contains(password.toLowerCase(Locale.ROOT))) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Password is too common.",
                    Map.of("password", "Choose a less predictable password or passphrase."));
        }
    }
}
