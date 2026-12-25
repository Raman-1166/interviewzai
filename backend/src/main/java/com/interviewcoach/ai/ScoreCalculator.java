package com.interviewcoach.ai;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Deterministic server-side calculation for overall score so LLMs cannot inflate totals.
 */
public final class ScoreCalculator {

    private ScoreCalculator() {
    }

    public static double computeOverall(
            int relevance,
            int clarity,
            int structure,
            int length,
            Integer resumeConsistency
    ) {
        double weighted;
        if (resumeConsistency != null) {
            // 25% relevance, 20% clarity, 20% structure, 15% length, 20% resume consistency
            weighted = relevance * 0.25
                    + clarity * 0.20
                    + structure * 0.20
                    + length * 0.15
                    + resumeConsistency * 0.20;
        } else {
            // Renormalize remaining 4 weights cleanly (sum = 0.80 -> 1.00)
            weighted = (relevance * 0.25
                    + clarity * 0.20
                    + structure * 0.20
                    + length * 0.15) / 0.80;
        }
        double clamped = Math.max(1.0, Math.min(10.0, weighted));
        return BigDecimal.valueOf(clamped)
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    public static int clampScore(int score) {
        return Math.max(1, Math.min(10, score));
    }
}
