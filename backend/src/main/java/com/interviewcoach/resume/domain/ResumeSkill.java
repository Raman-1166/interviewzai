package com.interviewcoach.resume.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "resume_skills")
public class ResumeSkill {

    @Id
    private UUID id;

    @Column(name = "resume_id", nullable = false)
    private UUID resumeId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 80)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SkillCategory category = SkillCategory.OTHER;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ResumeItemSource source;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ResumeSkill() {
    }

    public ResumeSkill(UUID id, UUID resumeId, UUID userId, String name, SkillCategory category, ResumeItemSource source, Instant now) {
        this.id = id;
        this.resumeId = resumeId;
        this.userId = userId;
        this.name = name;
        this.category = category == null ? SkillCategory.OTHER : category;
        this.source = source;
        this.createdAt = now;
    }

    public UUID getId() { return id; }
    public UUID getResumeId() { return resumeId; }
    public UUID getUserId() { return userId; }
    public String getName() { return name; }
    public SkillCategory getCategory() { return category; }
    public ResumeItemSource getSource() { return source; }
    public Instant getCreatedAt() { return createdAt; }
}
