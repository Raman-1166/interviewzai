package com.interviewcoach.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @Valid @NotNull Jwt jwt,
        @Valid @NotNull Cookie cookie,
        @Valid @NotNull Cors cors,
        @Valid @NotNull Auth auth,
        @Valid @NotNull Storage storage,
        @Valid @NotNull Mail mail,
        @Valid @NotNull RateLimit rateLimit,
        @Valid @NotNull Swagger swagger,
        @Valid @NotNull Ai ai,
        @Valid @NotNull Realtime realtime
) {
    public record Jwt(
            @NotBlank @Size(min = 32, message = "JWT secret must be at least 32 characters") String secret,
            @Min(5) @Max(60) int accessTtlMinutes,
            @Min(1) @Max(30) int refreshTtlDays
    ) {
    }

    public record Cookie(
            boolean secure,
            @NotBlank @Pattern(regexp = "Strict|Lax|None") String sameSite,
            @NotBlank String accessName,
            @NotBlank String refreshName,
            @NotBlank @Pattern(regexp = "^/api/v1/auth$") String refreshPath
    ) {
    }

    public record Cors(
            @NotBlank String allowedOrigins
    ) {
    }

    public record Auth(
            boolean requireEmailVerificationForFeatures,
            @Min(16) @Max(64) int argon2SaltLength,
            @Min(32) @Max(64) int argon2HashLength,
            @Min(1) @Max(4) int argon2Parallelism,
            @Min(16384) @Max(262144) int argon2MemoryKb,
            @Min(1) @Max(10) int argon2Iterations,
            @Min(1) @Max(72) int verifyTokenTtlHours,
            @Min(5) @Max(120) int resetTokenTtlMinutes
    ) {
    }

    public record Storage(
            @NotBlank @Pattern(regexp = "local|s3") String provider,
            @NotBlank String localDir,
            @Min(1024) @Max(10_485_760) long maxUploadBytes,
            String s3Endpoint,
            String s3Region,
            String s3Bucket,
            String s3AccessKey,
            String s3SecretKey
    ) {
    }

    public record Mail(
            @NotBlank @Pattern(regexp = "mock|smtp") String provider,
            String host,
            int port,
            String username,
            String password,
            @NotBlank String from
    ) {
    }

    public record RateLimit(
            boolean enabled,
            @Min(1) int authPerMinute,
            @Min(1) int apiPerMinute,
            @Min(1) int aiPerMinute
    ) {
    }

    public record Swagger(
            boolean enabled
    ) {
    }

    public record Ai(
            @NotBlank @Pattern(regexp = "mock|openai-compatible") String provider,
            String baseUrl,
            String apiKey,
            String model,
            @Min(1) @Max(120) int timeoutSeconds,
            @Min(0) @Max(5) int maxRetries,
            @Min(50) @Max(5000) long retryBackoffMillis
    ) {
    }

    public record Realtime(
            @NotBlank @Pattern(regexp = "mock|realtime-api") String provider
    ) {
    }
}
