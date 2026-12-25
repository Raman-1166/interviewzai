package com.hrroundtrainer.dto.response;

import java.util.List;

/**
 * Progress summary of one user. With no attempts, averages are 0 and the lists are empty.
 */
public record ProgressResponse(
        long totalAttempts,
        AverageScores averageScores,
        List<CategoryProgress> byCategory,
        List<TrendPoint> recentTrend
) {
}
