package com.interviewcoach.interview.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "interview_sessions")
public class InterviewSession {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "resume_id")
    private UUID resumeId;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(name = "target_role", length = 120)
    private String targetRole;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private InterviewStatus status = InterviewStatus.CREATED;

    @Column(name = "target_question_count", nullable = false)
    private short targetQuestionCount;

    @Column(name = "max_followups_per_question", nullable = false)
    private short maxFollowupsPerQuestion = 1;

    @Column(name = "max_total_followups", nullable = false)
    private short maxTotalFollowups = 3;

    @Column(name = "voice_enabled", nullable = false)
    private boolean voiceEnabled;

    @Column(name = "realtime_provider", nullable = false, length = 32)
    private String realtimeProvider = "mock";

    @Column(name = "audio_retention_opt_in", nullable = false)
    private boolean audioRetentionOptIn;

    @Column(name = "consent_record_id")
    private UUID consentRecordId;

    @Column(name = "overall_score", precision = 4, scale = 2)
    private BigDecimal overallScore;

    @Column(name = "avg_relevance", precision = 4, scale = 2)
    private BigDecimal avgRelevance;

    @Column(name = "avg_clarity", precision = 4, scale = 2)
    private BigDecimal avgClarity;

    @Column(name = "avg_structure", precision = 4, scale = 2)
    private BigDecimal avgStructure;

    @Column(name = "avg_length", precision = 4, scale = 2)
    private BigDecimal avgLength;

    @Column(name = "avg_resume_consistency", precision = 4, scale = 2)
    private BigDecimal avgResumeConsistency;

    @Column(name = "answered_count", nullable = false)
    private short answeredCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "report_status", nullable = false, length = 20)
    private ReportStatus reportStatus = ReportStatus.NONE;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "report_json", columnDefinition = "jsonb")
    private Map<String, Object> reportJson;

    @Column(name = "ai_provider", length = 40)
    private String aiProvider;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InterviewSession() {
    }

    public InterviewSession(
            UUID id,
            UUID userId,
            UUID resumeId,
            String title,
            String targetRole,
            short targetQuestionCount,
            boolean voiceEnabled,
            String realtimeProvider,
            String aiProvider,
            Instant now
    ) {
        this.id = id;
        this.userId = userId;
        this.resumeId = resumeId;
        this.title = title;
        this.targetRole = targetRole;
        this.status = InterviewStatus.CREATED;
        this.targetQuestionCount = targetQuestionCount;
        this.maxFollowupsPerQuestion = 1;
        this.maxTotalFollowups = 3;
        this.voiceEnabled = voiceEnabled;
        this.realtimeProvider = realtimeProvider;
        this.audioRetentionOptIn = false;
        this.answeredCount = 0;
        this.reportStatus = ReportStatus.NONE;
        this.aiProvider = aiProvider;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void grantConsentAndStart(UUID consentRecordId, boolean voiceEnabled, Instant now) {
        this.consentRecordId = consentRecordId;
        this.voiceEnabled = voiceEnabled;
        this.status = InterviewStatus.IN_PROGRESS;
        this.startedAt = now;
        this.updatedAt = now;
    }

    public void incrementAnswered(Instant now) {
        this.answeredCount++;
        this.updatedAt = now;
    }

    public void complete(
            BigDecimal overall,
            BigDecimal avgRel,
            BigDecimal avgCla,
            BigDecimal avgStr,
            BigDecimal avgLen,
            BigDecimal avgCons,
            Instant now
    ) {
        this.overallScore = overall;
        this.avgRelevance = avgRel;
        this.avgClarity = avgCla;
        this.avgStructure = avgStr;
        this.avgLength = avgLen;
        this.avgResumeConsistency = avgCons;
        this.status = InterviewStatus.COMPLETED;
        this.reportStatus = ReportStatus.PENDING;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public void abandon(Instant now) {
        this.status = InterviewStatus.ABANDONED;
        this.updatedAt = now;
    }

    public void markReportProcessing(Instant now) {
        this.reportStatus = ReportStatus.PROCESSING;
        this.updatedAt = now;
    }

    public void markReportCompleted(Map<String, Object> reportJson, Instant now) {
        this.reportJson = reportJson;
        this.reportStatus = ReportStatus.COMPLETED;
        this.updatedAt = now;
    }

    public void markReportFailed(Instant now) {
        this.reportStatus = ReportStatus.FAILED;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getResumeId() { return resumeId; }
    public String getTitle() { return title; }
    public String getTargetRole() { return targetRole; }
    public InterviewStatus getStatus() { return status; }
    public short getTargetQuestionCount() { return targetQuestionCount; }
    public short getMaxFollowupsPerQuestion() { return maxFollowupsPerQuestion; }
    public short getMaxTotalFollowups() { return maxTotalFollowups; }
    public boolean isVoiceEnabled() { return voiceEnabled; }
    public String getRealtimeProvider() { return realtimeProvider; }
    public boolean isAudioRetentionOptIn() { return audioRetentionOptIn; }
    public UUID getConsentRecordId() { return consentRecordId; }
    public BigDecimal getOverallScore() { return overallScore; }
    public BigDecimal getAvgRelevance() { return avgRelevance; }
    public BigDecimal getAvgClarity() { return avgClarity; }
    public BigDecimal getAvgStructure() { return avgStructure; }
    public BigDecimal getAvgLength() { return avgLength; }
    public BigDecimal getAvgResumeConsistency() { return avgResumeConsistency; }
    public short getAnsweredCount() { return answeredCount; }
    public ReportStatus getReportStatus() { return reportStatus; }
    public Map<String, Object> getReportJson() { return reportJson; }
    public String getAiProvider() { return aiProvider; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
