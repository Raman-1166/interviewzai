package com.hrroundtrainer.service;

import com.hrroundtrainer.domain.Attempt;
import com.hrroundtrainer.dto.response.AverageScores;
import com.hrroundtrainer.dto.response.CategoryProgress;
import com.hrroundtrainer.dto.response.ProgressResponse;
import com.hrroundtrainer.dto.response.TrendPoint;
import com.hrroundtrainer.repository.AttemptRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class ProgressService {

    private static final int TREND_POINTS = 10;

    private final AttemptRepository attemptRepository;

    public ProgressService(AttemptRepository attemptRepository) {
        this.attemptRepository = attemptRepository;
    }

    @Transactional(readOnly = true)
    public ProgressResponse getProgress(long userId) {
        List<Attempt> attempts = attemptRepository.findAllByUserIdWithQuestion(userId);
        if (attempts.isEmpty()) {
            return new ProgressResponse(0, new AverageScores(0, 0, 0, 0), List.of(), List.of());
        }

        long claritySum = 0;
        long structureSum = 0;
        long lengthSum = 0;
        Map<String, List<Attempt>> byCategory = new TreeMap<>();
        for (Attempt attempt : attempts) {
            claritySum += attempt.getClarityScore();
            structureSum += attempt.getStructureScore();
            lengthSum += attempt.getLengthScore();
            byCategory.computeIfAbsent(attempt.getQuestion().getCategory(), key -> new ArrayList<>()).add(attempt);
        }
        int total = attempts.size();
        AverageScores averageScores = new AverageScores(
                Scores.round1((double) claritySum / total),
                Scores.round1((double) structureSum / total),
                Scores.round1((double) lengthSum / total),
                Scores.round1((double) (claritySum + structureSum + lengthSum) / (3.0 * total)));

        List<CategoryProgress> categories = new ArrayList<>();
        for (Map.Entry<String, List<Attempt>> entry : byCategory.entrySet()) {
            List<Attempt> group = entry.getValue();
            int count = group.size();
            long c = 0;
            long s = 0;
            long l = 0;
            for (Attempt attempt : group) {
                c += attempt.getClarityScore();
                s += attempt.getStructureScore();
                l += attempt.getLengthScore();
            }
            categories.add(new CategoryProgress(
                    entry.getKey(),
                    count,
                    Scores.round1((double) c / count),
                    Scores.round1((double) s / count),
                    Scores.round1((double) l / count),
                    Scores.round1((double) (c + s + l) / (3.0 * count))));
        }

        List<TrendPoint> trend = new ArrayList<>();
        int fromIndex = Math.max(0, attempts.size() - TREND_POINTS);
        for (Attempt attempt : attempts.subList(fromIndex, attempts.size())) {
            trend.add(new TrendPoint(
                    attempt.getId(),
                    attempt.getCreatedAt() == null ? null : attempt.getCreatedAt().toInstant(ZoneOffset.UTC),
                    Scores.average(attempt.getClarityScore(), attempt.getStructureScore(), attempt.getLengthScore())));
        }

        return new ProgressResponse(total, averageScores, List.copyOf(categories), List.copyOf(trend));
    }
}
