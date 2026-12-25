package com.hrroundtrainer.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Typed view of the "app.*" configuration. Every value can come from an environment variable.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        Jwt jwt,
        Cookie cookie,
        Cors cors,
        RateLimit rateLimit,
        Swagger swagger,
        Ai ai
) {

    public record Jwt(String secret, @DefaultValue("120") long ttlMinutes) {
    }

    public record Cookie(
            @DefaultValue("true") boolean secure,
            @DefaultValue("Strict") String sameSite,
            @DefaultValue("JWT") String name
    ) {
    }

    public record Cors(@DefaultValue("http://localhost:3000") String allowedOrigin) {
    }

    public record RateLimit(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("10") int authPerMinute,
            @DefaultValue("60") int apiPerMinute,
            @DefaultValue("10") int attemptsPerMinute
    ) {
    }

    public record Swagger(@DefaultValue("true") boolean enabled) {
    }

    /**
     * AI provider settings. "mock" needs no values. "openai-compatible" needs baseUrl, apiKey and model.
     */
    public record Ai(
            @DefaultValue("mock") String provider,
            String baseUrl,
            String apiKey,
            String model,
            @DefaultValue("20") int timeoutSeconds,
            @DefaultValue("2") int maxRetries,
            @DefaultValue("250") long retryBackoffMillis
    ) {
    }
}
