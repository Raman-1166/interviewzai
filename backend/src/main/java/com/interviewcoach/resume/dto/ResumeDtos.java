package com.interviewcoach.resume.dto;

import com.interviewcoach.resume.domain.ResumeItemSource;
import com.interviewcoach.resume.domain.ResumeParseStatus;
import com.interviewcoach.resume.domain.SkillCategory;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ResumeDtos {

    private ResumeDtos() {
    }

    public record ResumeSummaryDto(
            UUID id,
            String originalFilename,
            String contentType,
            long sizeBytes,
            ResumeParseStatus parseStatus,
            String parseError,
            boolean active,
            int version,
            Instant parsedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record SkillDto(
            UUID id,
            String name,
            SkillCategory category,
            ResumeItemSource source
    ) {
    }

    public record ProjectDto(
            UUID id,
            String title,
            String roleTitle,
            String description,
            List<String> technologies,
            List<String> highlights,
            ResumeItemSource source,
            short sortOrder
    ) {
    }

    public record ResumeDetailDto(
            UUID id,
            String originalFilename,
            String contentType,
            long sizeBytes,
            ResumeParseStatus parseStatus,
            String parseError,
            String summary,
            BigDecimal experienceYears,
            boolean active,
            int version,
            List<SkillDto> skills,
            List<ProjectDto> projects,
            Instant parsedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record UploadAcceptedDto(
            UUID resumeId,
            UUID jobId,
            ResumeParseStatus parseStatus,
            String originalFilename
    ) {
    }

    public record UpdateProfileRequest(
            @Size(max = 2000) String summary,
            @DecimalMin("0.0") @DecimalMax("60.0") BigDecimal experienceYears
    ) {
    }

    public record AddSkillRequest(
            @NotBlank @Size(max = 80) String name,
            @NotNull SkillCategory category
    ) {
    }

    public record UpsertProjectRequest(
            @NotBlank @Size(max = 150) String title,
            @Size(max = 100) String roleTitle,
            @NotBlank @Size(max = 2000) String description,
            @Size(max = 15) List<@NotBlank @Size(max = 50) String> technologies,
            @Size(max = 10) List<@NotBlank @Size(max = 300) String> highlights
    ) {
    }
}
