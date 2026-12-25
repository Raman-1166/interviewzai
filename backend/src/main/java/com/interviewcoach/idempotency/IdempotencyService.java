package com.interviewcoach.idempotency;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.security.TokenHashUtil;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reusable idempotency guard for answer submission, training retries, and future payments.
 * Replays stored responses for identical retries and rejects conflicting payloads with 409.
 */
@Service
public class IdempotencyService {

    public static final String HEADER_NAME = "Idempotency-Key";
    private static final Pattern SAFE_KEY = Pattern.compile("^[A-Za-z0-9._:\\-]{8,128}$");
    private static final Duration KEY_TTL = Duration.ofHours(24);
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final IdempotencyKeyRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public IdempotencyService(IdempotencyKeyRepository repository, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public <T> ResponseEntity<T> execute(
            UUID userId,
            IdempotencyScope scope,
            String rawKey,
            Object canonicalPayload,
            int successStatus,
            Class<T> responseType,
            Supplier<T> action
    ) {
        String key = validateKey(rawKey);
        String requestHash = hashPayload(canonicalPayload);
        Instant now = clock.instant();

        Optional<IdempotencyKey> existingOpt = repository.findByUserIdAndScopeAndIdempotencyKey(userId, scope, key);
        IdempotencyKey record;
        if (existingOpt.isPresent()) {
            record = existingOpt.get();
            if (record.getExpiresAt().isBefore(now)) {
                record.restart(requestHash, now.plus(KEY_TTL), now);
                repository.save(record);
            } else if (record.getStatus() == IdempotencyStatus.COMPLETED) {
                if (!record.getRequestHash().equals(requestHash)) {
                    throw new ApiException(ErrorCode.IDEMPOTENCY_CONFLICT,
                            "Idempotency-Key was already used with a different request payload.");
                }
                T replayed = objectMapper.convertValue(record.getResponseBody(), responseType);
                int status = record.getHttpStatus() == null ? successStatus : record.getHttpStatus();
                return ResponseEntity.status(status).header("Idempotency-Replayed", "true").body(replayed);
            } else if (record.getStatus() == IdempotencyStatus.IN_PROGRESS) {
                throw new ApiException(ErrorCode.IDEMPOTENCY_CONFLICT,
                        "A request with this Idempotency-Key is currently in progress.");
            } else {
                // FAILED -> allow safe retry
                record.restart(requestHash, now.plus(KEY_TTL), now);
                repository.save(record);
            }
        } else {
            record = new IdempotencyKey(UuidV7.generate(), userId, scope, key, requestHash, now.plus(KEY_TTL), now);
            repository.saveAndFlush(record);
        }

        try {
            T result = action.get();
            Map<String, Object> serialized = objectMapper.convertValue(result, MAP_TYPE);
            record.markCompleted(successStatus, serialized, clock.instant());
            repository.save(record);
            return ResponseEntity.status(successStatus).body(result);
        } catch (RuntimeException ex) {
            record.markFailed(clock.instant());
            repository.save(record);
            throw ex;
        }
    }

    public static String validateKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new ApiException(ErrorCode.MISSING_HEADER, "Idempotency-Key header is required.");
        }
        String trimmed = rawKey.trim();
        if (!SAFE_KEY.matcher(trimmed).matches()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR,
                    "Idempotency-Key must be 8-128 characters (letters, digits, '.', '_', ':', '-').");
        }
        return trimmed;
    }

    private String hashPayload(Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            return TokenHashUtil.sha256Hex(json);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to hash idempotent request payload", ex);
        }
    }
}
