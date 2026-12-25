package com.interviewcoach.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

class AppPropertiesValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private static AppProperties validProperties(String refreshPath, String storageProvider, String aiProvider, String realtimeProvider, String jwtSecret) {
        return new AppProperties(
                new AppProperties.Jwt(jwtSecret, 15, 7),
                new AppProperties.Cookie(true, "Lax", "access_token", "refresh_token", refreshPath),
                new AppProperties.Cors("http://localhost:3000"),
                new AppProperties.Auth(true, 16, 32, 1, 65536, 3, 24, 30),
                new AppProperties.Storage(storageProvider, "./data/uploads", 5242880, "", "us-east-1", "", "", ""),
                new AppProperties.Mail("mock", "localhost", 1025, "", "", "no-reply@interviewcoach.local"),
                new AppProperties.RateLimit(true, 10, 120, 10),
                new AppProperties.Swagger(false),
                new AppProperties.Ai(aiProvider, "", "", "", 20, 2, 250),
                new AppProperties.Realtime(realtimeProvider)
        );
    }

    @Test
    void acceptsApprovedDefaults() {
        AppProperties props = validProperties(
                "/api/v1/auth",
                "local",
                "mock",
                "mock",
                "this-is-a-valid-32-character-secret-key"
        );
        assertThat(validator.validate(props)).isEmpty();
    }

    @Test
    void rejectsShortJwtSecretAndWrongRefreshPathAndInvalidProviders() {
        AppProperties props = validProperties(
                "/api/v1/auth/refresh",
                "ftp",
                "unknown",
                "webrtc-unregistered",
                "too-short"
        );
        assertThat(validator.validate(props)).hasSize(5);
    }
}
