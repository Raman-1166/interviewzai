package com.interviewcoach.evaluation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Shared 5-dimension evaluation row for both interview turns and training practice attempts.
 * FKs point TO interview_turns(id) and practice_attempts(id) with ON DELETE CASCADE so
 * deleting an interview, attempt, or account always removes linked evaluations automatically.
 */
@Entity
@Table(name = "answer_evaluations")
public class AnswerEvaluation {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "turn_id")
    private UUID turnId;

    @Column(name = "attempt_id")
    private UUID attemptId;

    @Column(name = "relevance_score", nullable = false)
    private short relevanceScore;

    @Column(name = "clarity_score", nullable = false)
    private short clarityScore;

    @Column(name = "structure_score", nullable = false)
    private short structureScore;

    @Column(name = "length_score", nullable = false)
    private short lengthScore;

    @Column(name = "resume_consistency_score")
    private Short resumeConsistencyScore;

    @Column(name = "overall_score", nullable = false, precision = 4, scale = 2)
    private BigDecimal overallScore;

    @Column(name = "is_demo_score", nullable = false)
    private boolean demoScore;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<String> strengths = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "improvement_tips", nullable = false, columnDefinition = "jsonb")
    private List<String> improvementTips = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "missing_star_parts", nullable = false, columnDefinition = "jsonb")
    private List<String> missingStarParts = new ArrayList<>();

    @Column(name = "consistency_notes", columnDefinition = "text")
    private String consistencyNotes;

    @Column(name = "better_answer", nullable = false, columnDefinition = "text")
    private String betterAnswer;

    @Column(name = "ai_provider", nullable = false, length = 40)
    private String aiProvider;

    @Column(name = "ai_model", length = 80)
    private String aiModel;

    @Column(name = "prompt_version", nullable = false, length = 20)
    private String promptVersion = "v1";

    @Column(name = "latency_ms")
    private Integer latencyMs;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AnswerEvaluation() {
    }

    public AnswerEvaluation(
            UUID id,
            UUID userId,
            UUID turnId,
            UUID attemptId,
            short relevanceScore,
            short clarityScore,
            short structureScore,
            short lengthScore,
            Short resumeConsistencyScore,
            BigDecimal overallScore,
            boolean demoScore,
            List<String> strengths,
            List<String> improvementTips,
            List<String> missingStarParts,
            String consistencyNotes,
            String betterAnswer,
            String aiProvider,
            String aiModel,
            Integer latencyMs,
            Instant createdAt
    ) {
        this.id = id;
        this.userId = userId;
        this.turnId = turnId;
        this.attemptId = attemptId;
        this.relevanceScore = relevanceScore;
        this.clarityScore = clarityScore;
        this.structureScore = structureScore;
        this.lengthScore = lengthScore;
        this.resumeConsistencyScore = resumeConsistencyScore;
        this.overallScore = overallScore;
        this.demoScore = demoScore;
        this.strengths = strengths == null ? new ArrayList<>() : new ArrayList<>(strengths);
        this.improvementTips = improvementTips == null ? new ArrayList<>() : new ArrayList<>(improvementTips);
        this.missingStarParts = missingStarParts == null ? new ArrayList<>() : new ArrayList<>(missingStarParts);
        this.consistencyNotes = consistencyNotes;
        this.betterAnswer = betterAnswer;
        this.aiProvider = aiProvider;
        this.aiModel = aiModel;
        this.promptVersion = "v1";
        this.latencyMs = latencyMs;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getTurnId() { return turnId; }
    public UUID getAttemptId() { return attemptId; }
    public short getRelevanceScore() { return relevanceScore; }
    public short getClarityScore() { return clarityScore; }
    public short getStructureScore() { return structureScore; }
    public short getLengthScore() { return lengthScore; }
    public Short getResumeConsistencyScore() { return resumeConsistencyScore; }
    public BigDecimal getOverallScore() { return overallScore; }
    public boolean isDemoScore() { return demoScore; }
    public List<String> getStrengths() { return List.copyOf(strengths); }
    public List<String> getImprovementTips() { return List.copyOf(improvementTips); }
    public List<String> getMissingStarParts() { return List.copyOf(missingStarParts); }
    public String getConsistencyNotes() { return consistencyNotes; }
    public String getBetterAnswer() { return betterAnswer; }
    public String getAiProvider() { return aiProvider; }
    public String getAiModel() { return aiModel; }
    public Integer getLatencyMs() { return latencyMs; }
    public Instant getCreatedAt() { return createdAt; }
}
