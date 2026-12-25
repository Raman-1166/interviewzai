package com.interviewcoach.common.logging;

import java.util.regex.Pattern;

/**
 * Defense-in-depth scrubbing for accidental PII or credential fragments in log strings.
 * Application code must still never intentionally log emails, answers, resumes, or tokens.
 */
public final class PiiMasker {

    private static final Pattern EMAIL = Pattern.compile(
            "[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}");
    private static final Pattern BEARER = Pattern.compile(
            "(?i)(Bearer\\s+)[A-Za-z0-9\\-._~+/]+=*");
    private static final Pattern JWT = Pattern.compile(
            "eyJ[A-Za-z0-9_\\-]{8,}\\.[A-Za-z0-9_\\-]{8,}\\.[A-Za-z0-9_\\-]{8,}");
    private static final Pattern SENSITIVE_KV = Pattern.compile(
            "(?i)((?:password|passwd|secret|api[_\\-]?key|access[_\\-]?token|refresh[_\\-]?token|cookie|set-cookie)\\s*[:=]\\s*['\"]?)([^\\s,'\";&]+)");

    private PiiMasker() {
    }

    public static String mask(String input) {
        if (input == null || input.isEmpty()) {
            return input;
        }
        String result = JWT.matcher(input).replaceAll("[REDACTED_JWT]");
        result = BEARER.matcher(result).replaceAll("$1[REDACTED_TOKEN]");
        result = SENSITIVE_KV.matcher(result).replaceAll("$1[REDACTED]");
        result = EMAIL.matcher(result).replaceAll("[REDACTED_EMAIL]");
        return result;
    }
}
