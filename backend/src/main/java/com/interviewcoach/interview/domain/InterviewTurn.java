package com.interviewcoach.interview.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "interview_turns")
public class InterviewTurn {

    @Id
    private UUID id;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "question_id")
    private UUID questionId;

    @Column(name = "parent_turn_id")
    private UUID parentTurnId;

    @Column(name = "sequence_no", nullable = false)
    private short sequenceNo;

    @Column(name = "followup_depth", nullable = false)
    private short followupDepth;

    @Column(name = "is_resume_based", nullable = false)
    private boolean resumeBased;

    @Column(name = "resume_ref_type", length = 16)
    private String resumeRefType;

    @Column(name = "resume_ref_label", length = 150)
    private String resumeRefLabel;

    @Column(name = "question_text", nullable = false, length = 800)
    private String questionText;

    @Column(name = "answer_text", columnDefinition = "text")
    private String answerText;

    @Enumerated(EnumType.STRING)
    @Column(name = "input_mode", length = 12)
    private InputMode inputMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "transcript_source", length = 24)
    private TranscriptSource transcriptSource;

    @Column(name = "audio_storage_key", length = 255)
    private String audioStorageKey;

    @Column(name = "word_count")
    private Integer wordCount;

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TurnStatus status = TurnStatus.PENDING;

    @Column(name = "asked_at")
    private Instant askedAt;

    @Column(name = "answered_at")
    private Instant answeredAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected InterviewTurn() {
    }

    public InterviewTurn(
            UUID id,
            UUID sessionId,
            UUID userId,
            UUID questionId,
            short sequenceNo,
            boolean resumeBased,
            String resumeRefType,
            String resumeRefLabel,
            String questionText,
            TurnStatus status,
            Instant now
    ) {
        this.id = id;
        this.sessionId = sessionId;
        this.userId = userId;
        this.questionId = questionId;
        this.sequenceNo = sequenceNo;
        this.followupDepth = 0;
        this.resumeBased = resumeBased;
        this.resumeRefType = resumeRefType;
        this.resumeRefLabel = resumeRefLabel;
        this.questionText = questionText;
        this.status = status;
        this.askedAt = status == TurnStatus.ASKED ? now : null;
        this.createdAt = now;
    }

    public void copyPromptFrom(InterviewTurn source) {
        this.questionId = source.questionId;
        this.parentTurnId = source.parentTurnId;
        this.followupDepth = source.followupDepth;
        this.resumeBased = source.resumeBased;
        this.resumeRefType = source.resumeRefType;
        this.resumeRefLabel = source.resumeRefLabel;
        this.questionText = source.questionText;
        this.status = TurnStatus.PENDING;
        this.askedAt = null;
    }

    public void overwriteAsFollowUp(UUID parentTurnId, short depth, String followUpText, String refLabel, Instant now) {
        this.questionId = null;
        this.parentTurnId = parentTurnId;
        this.followupDepth = depth;
        this.resumeBased = false;
        this.resumeRefType = null;
        this.resumeRefLabel = refLabel;
        this.questionText = followUpText;
        this.status = TurnStatus.ASKED;
        this.askedAt = now;
    }

    public void markAsked(Instant now) {
        this.status = TurnStatus.ASKED;
        this.askedAt = now;
    }

    public void recordAnswer(String answerText, InputMode mode, TranscriptSource source, int wordCount, Integer durationSeconds, Instant now) {
        this.answerText = answerText;
        this.inputMode = mode;
        this.transcriptSource = source;
        this.wordCount = wordCount;
        this.durationSeconds = durationSeconds;
        this.status = TurnStatus.EVALUATED;
        this.answeredAt = now;
    }

    public void markSkipped(Instant now) {
        this.status = TurnStatus.SKIPPED;
        this.answeredAt = now;
    }

    public UUID getId() { return id; }
    public UUID getSessionId() { return sessionId; }
    public UUID getUserId() { return userId; }
    public UUID getQuestionId() { return questionId; }
    public UUID getParentTurnId() { return parentTurnId; }
    public short getSequenceNo() { return sequenceNo; }
    public short getFollowupDepth() { return followupDepth; }
    public boolean isResumeBased() { return resumeBased; }
    public String getResumeRefType() { return resumeRefType; }
    public String getResumeRefLabel() { return resumeRefLabel; }
    public String getQuestionText() { return questionText; }
    public String getAnswerText() { return answerText; }
    public InputMode getInputMode() { return inputMode; }
    public TranscriptSource getTranscriptSource() { return transcriptSource; }
    public String getAudioStorageKey() { return audioStorageKey; }
    public Integer getWordCount() { return wordCount; }
    public Integer getDurationSeconds() { return durationSeconds; }
    public TurnStatus getStatus() { return status; }
    public Instant getAskedAt() { return askedAt; }
    public Instant getAnsweredAt() { return answeredAt; }
    public Instant getCreatedAt() { return createdAt; }
}
