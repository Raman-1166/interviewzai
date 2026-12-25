package com.hrroundtrainer.ai;

import java.util.List;

/**
 * Result of one AI feedback call. All scores are integers from 1 to 10.
 */
public record FeedbackResult(
        int clarityScore,
        int structureScore,
        int lengthScore,
        List<String> suggestions,
        String betterAnswer
) {
}
