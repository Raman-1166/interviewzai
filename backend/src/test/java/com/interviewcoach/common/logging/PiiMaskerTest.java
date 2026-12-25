package com.interviewcoach.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PiiMaskerTest {

    @Test
    void redactsEmailsJwtsBearerAndSecretKeyValues() {
        String raw = "login failed for ana.smith+1@example.com with "
                + "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.signature12345 "
                + "password=MySecretPassword! api_key=sk-1234567890 refresh_token=abcDEF123";

        String masked = PiiMasker.mask(raw);

        assertThat(masked)
                .doesNotContain("ana.smith+1@example.com")
                .doesNotContain("eyJhbGciOiJIUzI1NiJ9")
                .doesNotContain("MySecretPassword!")
                .doesNotContain("sk-1234567890")
                .doesNotContain("abcDEF123")
                .contains("[REDACTED_EMAIL]")
                .contains("[REDACTED_JWT]")
                .contains("password=[REDACTED]")
                .contains("api_key=[REDACTED]")
                .contains("refresh_token=[REDACTED]");
    }

    @Test
    void redactsStandaloneJwtAndBearerToken() {
        String jwt = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ1c2VyLTEyMzQifQ.sig_value_here";
        assertThat(PiiMasker.mask("token=" + jwt)).isEqualTo("token=[REDACTED_JWT]");
        assertThat(PiiMasker.mask("Header " + jwt)).isEqualTo("Header [REDACTED_JWT]");
        assertThat(PiiMasker.mask("Authorization: Bearer opaque_token_xyz")).isEqualTo("Authorization: Bearer [REDACTED_TOKEN]");
    }

    @Test
    void handlesNullEmptyAndCleanStrings() {
        assertThat(PiiMasker.mask(null)).isNull();
        assertThat(PiiMasker.mask("")).isEmpty();
        assertThat(PiiMasker.mask("http_request_completed")).isEqualTo("http_request_completed");
    }
}
