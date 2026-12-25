package com.interviewcoach.security;

import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.config.AppProperties;
import org.springframework.stereotype.Component;

/**
 * Blocks resume upload and interview start for unverified accounts when enabled.
 */
@Component
public class EmailVerifiedGuard {

    private final boolean required;

    public EmailVerifiedGuard(AppProperties properties) {
        this.required = properties.auth().requireEmailVerificationForFeatures();
    }

    public void requireVerified(UserPrincipal principal) {
        if (required && (principal == null || !principal.emailVerified())) {
            throw new ApiException(
                    ErrorCode.EMAIL_NOT_VERIFIED,
                    "Please verify your email address before using this feature."
            );
        }
    }
}
