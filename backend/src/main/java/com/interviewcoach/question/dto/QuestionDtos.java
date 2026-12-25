package com.interviewcoach.question.dto;

import com.interviewcoach.question.domain.QuestionDifficulty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class QuestionDtos {

    private QuestionDtos() {
    }

    public record QuestionDto(
            UUID id,
            String category,
            QuestionDifficulty difficulty,
            String questionText,
            String evaluationHint,
            List<String> tags
    ) {
    }

    public record AdminQuestionDto(
            UUID id,
            String category,
            QuestionDifficulty difficulty,
            String questionText,
            String evaluationHint,
            List<String> tags,
            boolean active,
            UUID createdBy,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record CategoryCountDto(
            String category,
            long count
    ) {
    }

    public record UpsertQuestionRequest(
            @NotBlank @Size(max = 80) String category,
            @NotNull QuestionDifficulty difficulty,
            @NotBlank @Size(min = 8, max = 600) String questionText,
            @Size(max = 500) String evaluationHint,
            @Size(max = 10) List<@NotBlank @Size(max = 40) String> tags
    ) {
    }

    public record UpdateQuestionStatusRequest(
            @NotNull Boolean active
    ) {
    }

    public record AuditLogDto(
            UUID id,
            UUID actorUserId,
            String action,
            String entityType,
            UUID entityId,
            Map<String, Object> metadata,
            Instant createdAt
    ) {
    }

    public record AdminMetricsSummaryDto(
            long totalQuestions,
            long activeQuestions,
            long inactiveQuestions,
            long totalUsers,
            long verifiedUsers,
            long totalSessions,
            long completedSessions,
            long totalPracticeAttempts
    ) {
    }
}
