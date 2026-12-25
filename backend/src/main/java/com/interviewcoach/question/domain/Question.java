package com.interviewcoach.question.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "questions")
public class Question {

    @Id
    private UUID id;

    @Column(nullable = false, length = 80)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuestionDifficulty difficulty = QuestionDifficulty.MEDIUM;

    @Column(name = "question_text", nullable = false, length = 600)
    private String questionText;

    @Column(name = "evaluation_hint", length = 500)
    private String evaluationHint;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<String> tags = new ArrayList<>();

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Question() {
    }

    public Question(
            UUID id,
            String category,
            QuestionDifficulty difficulty,
            String questionText,
            String evaluationHint,
            List<String> tags,
            UUID createdBy,
            Instant now
    ) {
        this.id = id;
        this.category = category;
        this.difficulty = difficulty;
        this.questionText = questionText;
        this.evaluationHint = evaluationHint;
        this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags);
        this.active = true;
        this.createdBy = createdBy;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(
            String category,
            QuestionDifficulty difficulty,
            String questionText,
            String evaluationHint,
            List<String> tags,
            Instant now
    ) {
        this.category = category;
        this.difficulty = difficulty;
        this.questionText = questionText;
        this.evaluationHint = evaluationHint;
        this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags);
        this.updatedAt = now;
    }

    public void setActive(boolean active, Instant now) {
        this.active = active;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public String getCategory() {
        return category;
    }

    public QuestionDifficulty getDifficulty() {
        return difficulty;
    }

    public String getQuestionText() {
        return questionText;
    }

    public String getEvaluationHint() {
        return evaluationHint;
    }

    public List<String> getTags() {
        return List.copyOf(tags);
    }

    public boolean isActive() {
        return active;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
