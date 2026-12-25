package com.hrroundtrainer.dto.response;

import java.time.Instant;

/**
 * Short view of an attempt for the history list.
 */
public record AttemptSummaryResponse(
        long id,
        long questionId,
        String questionText,
        String category,
        int clarityScore,
        int structureScore,
        int lengthScore,
        double averageScore,
        Instant createdAt
) {
}
