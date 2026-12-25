package com.interviewcoach.queue.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "background_jobs")
public class BackgroundJob {

    @Id
    private UUID id;

    @Column(name = "user_id")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "job_type", nullable = false, length = 40)
    private JobType jobType;

    @Column(name = "resource_id")
    private UUID resourceId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> payload = new LinkedHashMap<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private JobStatus status = JobStatus.PENDING;

    @Column(name = "attempt_count", nullable = false)
    private short attemptCount;

    @Column(name = "max_attempts", nullable = false)
    private short maxAttempts = 3;

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @Column(name = "stream_message_id", length = 64)
    private String streamMessageId;

    @Column(name = "run_after", nullable = false)
    private Instant runAfter;

    @Column(name = "locked_at")
    private Instant lockedAt;

    @Column(name = "worker_id", length = 80)
    private String workerId;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BackgroundJob() {
    }

    public BackgroundJob(
            UUID id,
            UUID userId,
            JobType jobType,
            UUID resourceId,
            Map<String, Object> payload,
            short maxAttempts,
            Instant now
    ) {
        this.id = id;
        this.userId = userId;
        this.jobType = jobType;
        this.resourceId = resourceId;
        this.payload = payload == null ? new LinkedHashMap<>() : new LinkedHashMap<>(payload);
        this.status = JobStatus.PENDING;
        this.attemptCount = 0;
        this.maxAttempts = maxAttempts;
        this.runAfter = now;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markQueued(String streamMessageId, Instant now) {
        this.status = JobStatus.QUEUED;
        this.streamMessageId = streamMessageId;
        this.updatedAt = now;
    }

    public void markProcessing(String workerId, Instant now) {
        this.status = JobStatus.PROCESSING;
        this.workerId = workerId;
        this.lockedAt = now;
        this.attemptCount++;
        this.updatedAt = now;
    }

    public void markCompleted(Instant now) {
        this.status = JobStatus.COMPLETED;
        this.completedAt = now;
        this.lockedAt = null;
        this.lastError = null;
        this.updatedAt = now;
    }

    public void markFailedOrDeadLetter(String sanitizedError, Instant now, Instant nextRunAfter) {
        this.lastError = sanitizedError != null && sanitizedError.length() > 1000
                ? sanitizedError.substring(0, 1000)
                : sanitizedError;
        this.lockedAt = null;
        this.updatedAt = now;
        if (this.attemptCount >= this.maxAttempts) {
            this.status = JobStatus.DEAD_LETTER;
        } else {
            this.status = JobStatus.FAILED;
            this.runAfter = nextRunAfter;
        }
    }

    public void forceDeadLetter(String sanitizedError, Instant now) {
        this.lastError = sanitizedError != null && sanitizedError.length() > 1000
                ? sanitizedError.substring(0, 1000)
                : sanitizedError;
        this.status = JobStatus.DEAD_LETTER;
        this.lockedAt = null;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public JobType getJobType() {
        return jobType;
    }

    public UUID getResourceId() {
        return resourceId;
    }

    public Map<String, Object> getPayload() {
        return Map.copyOf(payload);
    }

    public JobStatus getStatus() {
        return status;
    }

    public short getAttemptCount() {
        return attemptCount;
    }

    public short getMaxAttempts() {
        return maxAttempts;
    }

    public String getLastError() {
        return lastError;
    }

    public String getStreamMessageId() {
        return streamMessageId;
    }

    public Instant getRunAfter() {
        return runAfter;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
