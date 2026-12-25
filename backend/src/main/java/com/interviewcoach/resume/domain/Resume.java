package com.interviewcoach.resume.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "resumes")
public class Resume {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "storage_key", nullable = false, length = 255)
    private String storageKey;

    @Column(nullable = false, length = 64, columnDefinition = "bpchar(64)")
    private String sha256;

    @Enumerated(EnumType.STRING)
    @Column(name = "parse_status", nullable = false, length = 20)
    private ResumeParseStatus parseStatus = ResumeParseStatus.PENDING;

    @Column(name = "parse_error", length = 500)
    private String parseError;

    @Column(name = "raw_text", columnDefinition = "text")
    private String rawText;

    @Column(columnDefinition = "text")
    private String summary;

    @Column(name = "experience_years", precision = 4, scale = 1)
    private BigDecimal experienceYears;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private int version = 1;

    @Column(name = "parsed_at")
    private Instant parsedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Resume() {
    }

    public Resume(
            UUID id,
            UUID userId,
            String originalFilename,
            String contentType,
            long sizeBytes,
            String storageKey,
            String sha256,
            boolean active,
            Instant now
    ) {
        this.id = id;
        this.userId = userId;
        this.originalFilename = originalFilename;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.storageKey = storageKey;
        this.sha256 = sha256;
        this.parseStatus = ResumeParseStatus.PENDING;
        this.active = active;
        this.version = 1;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markProcessing(Instant now) {
        this.parseStatus = ResumeParseStatus.PROCESSING;
        this.parseError = null;
        this.updatedAt = now;
    }

    public void markParsed(String rawText, String summary, BigDecimal experienceYears, Instant now) {
        this.rawText = rawText;
        this.summary = summary;
        this.experienceYears = experienceYears;
        this.parseStatus = ResumeParseStatus.COMPLETED;
        this.parseError = null;
        this.parsedAt = now;
        this.version++;
        this.updatedAt = now;
    }

    public void markParseFailed(String error, Instant now) {
        this.parseStatus = ResumeParseStatus.FAILED;
        this.parseError = error != null && error.length() > 500 ? error.substring(0, 500) : error;
        this.updatedAt = now;
    }

    public void updateProfile(String summary, BigDecimal experienceYears, Instant now) {
        this.summary = summary;
        this.experienceYears = experienceYears;
        this.version++;
        this.updatedAt = now;
    }

    public void bumpVersion(Instant now) {
        this.version++;
        this.updatedAt = now;
    }

    public void setActive(boolean active, Instant now) {
        this.active = active;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getOriginalFilename() { return originalFilename; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public String getStorageKey() { return storageKey; }
    public String getSha256() { return sha256; }
    public ResumeParseStatus getParseStatus() { return parseStatus; }
    public String getParseError() { return parseError; }
    public String getRawText() { return rawText; }
    public String getSummary() { return summary; }
    public BigDecimal getExperienceYears() { return experienceYears; }
    public boolean isActive() { return active; }
    public int getVersion() { return version; }
    public Instant getParsedAt() { return parsedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
