package com.interviewcoach.security;

import com.interviewcoach.auth.domain.UserRole;
import com.interviewcoach.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

/**
 * Signs and verifies short-lived HS256 access JWTs without placing PII (such as email) in claims.
 */
@Service
public class JwtService {

    public static final String ISSUER = "ai-hr-interview-coach";
    private static final String CLAIM_VERSION = "ver";
    private static final String CLAIM_ROLE = "role";

    private final SecretKey signingKey;
    private final Duration accessTtl;
    private final Clock clock;

    public JwtService(AppProperties properties, Clock clock) {
        byte[] keyBytes = properties.jwt().secret().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalArgumentException("JWT secret must be at least 32 bytes.");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.accessTtl = Duration.ofMinutes(properties.jwt().accessTtlMinutes());
        this.clock = clock;
    }

    public String createAccessToken(UUID userId, UserRole role, int tokenVersion) {
        Instant now = clock.instant();
        Instant expiry = now.plus(accessTtl);
        return Jwts.builder()
                .issuer(ISSUER)
                .subject(userId.toString())
                .claim(CLAIM_VERSION, tokenVersion)
                .claim(CLAIM_ROLE, role.name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    public Optional<ParsedAccessToken> parseAccessToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(ISSUER)
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            UUID userId = UUID.fromString(claims.getSubject());
            Integer version = claims.get(CLAIM_VERSION, Integer.class);
            String roleName = claims.get(CLAIM_ROLE, String.class);
            if (version == null || roleName == null) {
                return Optional.empty();
            }
            return Optional.of(new ParsedAccessToken(userId, UserRole.valueOf(roleName), version));
        } catch (JwtException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    public record ParsedAccessToken(UUID userId, UserRole role, int tokenVersion) {
    }
}
