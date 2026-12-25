package com.interviewcoach.resume.domain;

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
@Table(name = "resume_projects")
public class ResumeProject {

    @Id
    private UUID id;

    @Column(name = "resume_id", nullable = false)
    private UUID resumeId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(name = "role_title", length = 100)
    private String roleTitle;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<String> technologies = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<String> highlights = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ResumeItemSource source;

    @Column(name = "sort_order", nullable = false)
    private short sortOrder;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ResumeProject() {
    }

    public ResumeProject(
            UUID id,
            UUID resumeId,
            UUID userId,
            String title,
            String roleTitle,
            String description,
            List<String> technologies,
            List<String> highlights,
            ResumeItemSource source,
            short sortOrder,
            Instant now
    ) {
        this.id = id;
        this.resumeId = resumeId;
        this.userId = userId;
        this.title = title;
        this.roleTitle = roleTitle;
        this.description = description;
        this.technologies = technologies == null ? new ArrayList<>() : new ArrayList<>(technologies);
        this.highlights = highlights == null ? new ArrayList<>() : new ArrayList<>(highlights);
        this.source = source;
        this.sortOrder = sortOrder;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String title, String roleTitle, String description, List<String> technologies, List<String> highlights, Instant now) {
        this.title = title;
        this.roleTitle = roleTitle;
        this.description = description;
        this.technologies = technologies == null ? new ArrayList<>() : new ArrayList<>(technologies);
        this.highlights = highlights == null ? new ArrayList<>() : new ArrayList<>(highlights);
        this.source = ResumeItemSource.USER_ADDED;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getResumeId() { return resumeId; }
    public UUID getUserId() { return userId; }
    public String getTitle() { return title; }
    public String getRoleTitle() { return roleTitle; }
    public String getDescription() { return description; }
    public List<String> getTechnologies() { return List.copyOf(technologies); }
    public List<String> getHighlights() { return List.copyOf(highlights); }
    public ResumeItemSource getSource() { return source; }
    public short getSortOrder() { return sortOrder; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
