package com.interviewcoach.training.domain;

import com.interviewcoach.interview.domain.InputMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "practice_attempts")
public class PracticeAttempt {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "question_id")
    private UUID questionId;

    @Column(name = "question_text", nullable = false, length = 800)
    private String questionText;

    @Column(name = "resume_id")
    private UUID resumeId;

    @Column(name = "source_turn_id")
    private UUID sourceTurnId;

    @Column(name = "retry_of_attempt_id")
    private UUID retryOfAttemptId;

    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber = 1;

    @Column(name = "answer_text", nullable = false, columnDefinition = "text")
    private String answerText;

    @Enumerated(EnumType.STRING)
    @Column(name = "input_mode", nullable = false, length = 12)
    private InputMode inputMode = InputMode.TEXT;

    @Column(name = "word_count", nullable = false)
    private int wordCount;

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PracticeAttempt() {
    }

    public PracticeAttempt(
            UUID id,
            UUID userId,
            UUID questionId,
            String questionText,
            UUID resumeId,
            UUID sourceTurnId,
            UUID retryOfAttemptId,
            int attemptNumber,
            String answerText,
            InputMode inputMode,
            int wordCount,
            Integer durationSeconds,
            Instant createdAt
    ) {
        this.id = id;
        this.userId = userId;
        this.questionId = questionId;
        this.questionText = questionText;
        this.resumeId = resumeId;
        this.sourceTurnId = sourceTurnId;
        this.retryOfAttemptId = retryOfAttemptId;
        this.attemptNumber = attemptNumber;
        this.answerText = answerText;
        this.inputMode = inputMode;
        this.wordCount = wordCount;
        this.durationSeconds = durationSeconds;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getQuestionId() { return questionId; }
    public String getQuestionText() { return questionText; }
    public UUID getResumeId() { return resumeId; }
    public UUID getSourceTurnId() { return sourceTurnId; }
    public UUID getRetryOfAttemptId() { return retryOfAttemptId; }
    public int getAttemptNumber() { return attemptNumber; }
    public String getAnswerText() { return answerText; }
    public InputMode getInputMode() { return inputMode; }
    public int getWordCount() { return wordCount; }
    public Integer getDurationSeconds() { return durationSeconds; }
    public Instant getCreatedAt() { return createdAt; }
}
