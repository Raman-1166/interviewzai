package com.interviewcoach.dashboard.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class DashboardDtos {

    private DashboardDtos() {
    }

    public record DimensionAveragesDto(
            BigDecimal relevance,
            BigDecimal clarity,
            BigDecimal structure,
            BigDecimal length,
            BigDecimal resumeConsistency,
            BigDecimal overall
    ) {
    }

    public record TrendPointDto(
            Instant timestamp,
            String type,
            UUID itemId,
            String label,
            BigDecimal overallScore,
            boolean isDemoScore
    ) {
    }

    public record CategoryScoreDto(
            String category,
            long count,
            BigDecimal avgOverall
    ) {
    }

    public record DashboardSummaryDto(
            long totalInterviews,
            long completedInterviews,
            long totalPracticeAttempts,
            long totalEvaluations,
            long bookmarkedCount,
            boolean hasActiveResume,
            long activeResumeSkillCount,
            long activeResumeProjectCount,
            String activeResumeStatus,
            DimensionAveragesDto averages,
            String weakestDimension,
            String strongestDimension,
            List<TrendPointDto> recentTrend,
            List<CategoryScoreDto> categoryScores,
            boolean containsDemoScores
    ) {
    }

    public record HistoryItemDto(
            UUID id,
            String type,
            String title,
            String subtitle,
            String status,
            BigDecimal overallScore,
            boolean isDemoScore,
            Instant createdAt
    ) {
    }
}
