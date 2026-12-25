package com.interviewcoach.bookmark.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "bookmarks")
public class Bookmark {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "question_id")
    private UUID questionId;

    @Column(name = "turn_id")
    private UUID turnId;

    @Column(name = "attempt_id")
    private UUID attemptId;

    @Column(length = 400)
    private String note;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Bookmark() {
    }

    public Bookmark(UUID id, UUID userId, UUID questionId, UUID turnId, UUID attemptId, String note, Instant createdAt) {
        this.id = id;
        this.userId = userId;
        this.questionId = questionId;
        this.turnId = turnId;
        this.attemptId = attemptId;
        this.note = note;
        this.createdAt = createdAt;
    }

    public BookmarkType resolveType() {
        if (questionId != null) return BookmarkType.QUESTION;
        if (turnId != null) return BookmarkType.TURN;
        return BookmarkType.ATTEMPT;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getQuestionId() { return questionId; }
    public UUID getTurnId() { return turnId; }
    public UUID getAttemptId() { return attemptId; }
    public String getNote() { return note; }
    public Instant getCreatedAt() { return createdAt; }
}
