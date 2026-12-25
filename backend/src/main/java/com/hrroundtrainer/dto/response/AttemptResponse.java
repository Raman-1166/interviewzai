package com.hrroundtrainer.dto.response;

import java.time.Instant;
import java.util.List;

/**
 * Full attempt with the stored answer and the AI feedback.
 */
public record AttemptResponse(
        long id,
        long questionId,
        String questionText,
        String category,
        String answerText,
        int clarityScore,
        int structureScore,
        int lengthScore,
        double averageScore,
        List<String> suggestions,
        String betterAnswer,
        String provider,
        Instant createdAt
) {
}
