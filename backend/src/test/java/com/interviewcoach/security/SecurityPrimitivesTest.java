package com.interviewcoach.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.interviewcoach.auth.domain.UserRole;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.config.AppProperties;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

class SecurityPrimitivesTest {

    private static AppProperties props(String secret, boolean secure, boolean requireVerified) {
        return new AppProperties(
                new AppProperties.Jwt(secret, 15, 7),
                new AppProperties.Cookie(secure, "Lax", "access_token", "refresh_token", "/api/v1/auth"),
                new AppProperties.Cors("http://localhost:3000"),
                new AppProperties.Auth(requireVerified, 16, 32, 1, 65536, 3, 24, 30),
                new AppProperties.Storage("local", "./target/test-uploads", 5242880, "", "us-east-1", "", "", ""),
                new AppProperties.Mail("mock", "localhost", 1025, "", "", "no-reply@interviewcoach.local"),
                new AppProperties.RateLimit(true, 10, 120, 10),
                new AppProperties.Swagger(false),
                new AppProperties.Ai("mock", "", "", "", 20, 2, 250),
                new AppProperties.Realtime("mock")
        );
    }

    @Test
    void tokenHashUtilGeneratesUniqueTokensAndDeterministicSha256() {
        String t1 = TokenHashUtil.generateOpaqueToken();
        String t2 = TokenHashUtil.generateOpaqueToken();
        assertThat(t1).isNotEqualTo(t2).hasSizeGreaterThanOrEqualTo(43);
        assertThat(TokenHashUtil.sha256Hex("abc"))
                .isEqualTo(TokenHashUtil.sha256Hex("abc"))
                .hasSize(64);
        assertThat(TokenHashUtil.sha256Hex(null)).isNull();
    }

    @Test
    void passwordPolicyAcceptsPassphrasesAndRejectsShortOrCommonPasswords() {
        PasswordPolicy.validate("correct horse battery staple");
        assertThatThrownBy(() -> PasswordPolicy.validate("short1!"))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.VALIDATION_ERROR);
        assertThatThrownBy(() -> PasswordPolicy.validate("Password1234"))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.VALIDATION_ERROR);
        assertThatThrownBy(() -> PasswordPolicy.validate("x".repeat(129)))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.VALIDATION_ERROR);
    }

    @Test
    void jwtServiceSignsWithoutEmailClaimAndRejectsExpiredTamperedAndWrongKey() {
        Instant t0 = Instant.parse("2026-12-25T10:00:00Z");
        Clock clock = Clock.fixed(t0, ZoneOffset.UTC);
        String secret = "a-very-strong-test-secret-key-with-at-least-32-bytes";
        JwtService jwtService = new JwtService(props(secret, true, true), clock);
        UUID userId = UuidV7.generate();

        String token = jwtService.createAccessToken(userId, UserRole.USER, 3);
        String payloadJson = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]), StandardCharsets.UTF_8);
        assertThat(payloadJson).doesNotContain("email", "@");

        JwtService.ParsedAccessToken parsed = jwtService.parseAccessToken(token).orElseThrow();
        assertThat(parsed.userId()).isEqualTo(userId);
        assertThat(parsed.role()).isEqualTo(UserRole.USER);
        assertThat(parsed.tokenVersion()).isEqualTo(3);

        // Tampered signature
        assertThat(jwtService.parseAccessToken(token + "x")).isEmpty();

        // Wrong secret
        JwtService otherKey = new JwtService(props("another-completely-different-32-byte-secret-key!", true, true), clock);
        assertThat(otherKey.parseAccessToken(token)).isEmpty();

        // Expired token
        JwtService later = new JwtService(props(secret, true, true), Clock.fixed(t0.plus(Duration.ofMinutes(16)), ZoneOffset.UTC));
        assertThat(later.parseAccessToken(token)).isEmpty();

        // Short secret rejected
        assertThatThrownBy(() -> new JwtService(props("short", true, true), clock))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cookieServiceScopesRefreshCookieToAuthPath() {
        CookieService service = new CookieService(props("a-very-strong-test-secret-key-with-at-least-32-bytes", true, true));
        ResponseCookie access = service.buildAccessCookie("jwt", Duration.ofMinutes(15));
        ResponseCookie refresh = service.buildRefreshCookie("ref", Duration.ofDays(7));

        assertThat(access.isHttpOnly()).isTrue();
        assertThat(access.isSecure()).isTrue();
        assertThat(access.getSameSite()).isEqualTo("Lax");
        assertThat(access.getPath()).isEqualTo("/");

        assertThat(refresh.isHttpOnly()).isTrue();
        assertThat(refresh.isSecure()).isTrue();
        assertThat(refresh.getSameSite()).isEqualTo("Lax");
        assertThat(refresh.getPath()).isEqualTo("/api/v1/auth");
    }

    @Test
    void emailVerifiedGuardBlocksOnlyWhenEnabledAndUnverified() {
        UserPrincipal unverified = new UserPrincipal(UuidV7.generate(), "a@b.com", "A", UserRole.USER, false, 0);
        UserPrincipal verified = new UserPrincipal(UuidV7.generate(), "a@b.com", "A", UserRole.USER, true, 0);

        EmailVerifiedGuard strict = new EmailVerifiedGuard(props("a-very-strong-test-secret-key-with-at-least-32-bytes", false, true));
        assertThatThrownBy(() -> strict.requireVerified(unverified))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.EMAIL_NOT_VERIFIED);
        strict.requireVerified(verified);

        EmailVerifiedGuard disabled = new EmailVerifiedGuard(props("a-very-strong-test-secret-key-with-at-least-32-bytes", false, false));
        disabled.requireVerified(unverified);
    }
}
