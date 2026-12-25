package com.interviewcoach.idempotency;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "idempotency_keys")
public class IdempotencyKey {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 48)
    private IdempotencyScope scope;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, length = 64, columnDefinition = "bpchar(64)")
    private String requestHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private IdempotencyStatus status;

    @Column(name = "http_status")
    private Short httpStatus;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_body", columnDefinition = "jsonb")
    private Map<String, Object> responseBody;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected IdempotencyKey() {
    }

    public IdempotencyKey(
            UUID id,
            UUID userId,
            IdempotencyScope scope,
            String idempotencyKey,
            String requestHash,
            Instant expiresAt,
            Instant now
    ) {
        this.id = id;
        this.userId = userId;
        this.scope = scope;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.status = IdempotencyStatus.IN_PROGRESS;
        this.expiresAt = expiresAt;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markCompleted(int httpStatus, Map<String, Object> body, Instant now) {
        this.status = IdempotencyStatus.COMPLETED;
        this.httpStatus = (short) httpStatus;
        this.responseBody = body;
        this.updatedAt = now;
    }

    public void markFailed(Instant now) {
        this.status = IdempotencyStatus.FAILED;
        this.updatedAt = now;
    }

    public void restart(String requestHash, Instant expiresAt, Instant now) {
        this.requestHash = requestHash;
        this.status = IdempotencyStatus.IN_PROGRESS;
        this.httpStatus = null;
        this.responseBody = null;
        this.expiresAt = expiresAt;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public IdempotencyScope getScope() { return scope; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestHash() { return requestHash; }
    public IdempotencyStatus getStatus() { return status; }
    public Short getHttpStatus() { return httpStatus; }
    public Map<String, Object> getResponseBody() { return responseBody; }
    public Instant getExpiresAt() { return expiresAt; }
}
