package com.hrroundtrainer.security;

import com.hrroundtrainer.config.AppProperties;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-key-that-is-long-enough-for-hs256";

    private static JwtService service(String secret, long ttlMinutes) {
        AppProperties properties = new AppProperties(
                new AppProperties.Jwt(secret, ttlMinutes),
                new AppProperties.Cookie(true, "Strict", "JWT"),
                new AppProperties.Cors("http://localhost:3000"),
                new AppProperties.RateLimit(true, 10, 60, 10),
                new AppProperties.Swagger(true),
                new AppProperties.Ai("mock", "", "", "", 20, 2, 250));
        return new JwtService(properties);
    }

    @Test
    void generatesAndParsesToken() {
        JwtService jwtService = service(SECRET, 120);

        String token = jwtService.generateToken(42L, 3);

        Optional<JwtService.ParsedToken> parsed = jwtService.parseToken(token);
        assertThat(parsed).isPresent();
        assertThat(parsed.get().userId()).isEqualTo(42L);
        assertThat(parsed.get().tokenVersion()).isEqualTo(3);
        assertThat(jwtService.ttlSeconds()).isEqualTo(7200);
    }

    @Test
    void rejectsExpiredToken() {
        JwtService jwtService = service(SECRET, -1);

        String token = jwtService.generateToken(42L, 0);

        assertThat(jwtService.parseToken(token)).isEmpty();
    }

    @Test
    void rejectsTokenSignedWithAnotherKey() {
        String token = service("a-completely-different-secret-key-for-the-test", 120).generateToken(42L, 0);

        assertThat(service(SECRET, 120).parseToken(token)).isEmpty();
    }

    @Test
    void rejectsTamperedToken() {
        JwtService jwtService = service(SECRET, 120);
        String token = jwtService.generateToken(42L, 0);
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThat(jwtService.parseToken(tampered)).isEmpty();
    }

    @Test
    void rejectsGarbageAndBlankTokens() {
        JwtService jwtService = service(SECRET, 120);

        assertThat(jwtService.parseToken("not-a-jwt")).isEmpty();
        assertThat(jwtService.parseToken("")).isEmpty();
        assertThat(jwtService.parseToken(null)).isEmpty();
    }

    @Test
    void failsFastWhenSecretIsMissingOrTooShort() {
        assertThatThrownBy(() -> service(null, 120))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
        assertThatThrownBy(() -> service("short-secret", 120))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }
}
