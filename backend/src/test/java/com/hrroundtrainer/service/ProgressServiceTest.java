package com.hrroundtrainer.service;

import com.hrroundtrainer.domain.Attempt;
import com.hrroundtrainer.domain.Question;
import com.hrroundtrainer.domain.User;
import com.hrroundtrainer.dto.response.ProgressResponse;
import com.hrroundtrainer.repository.AttemptRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProgressServiceTest {

    @Mock
    private AttemptRepository attemptRepository;

    private ProgressService progressService;

    @BeforeEach
    void setUp() {
        progressService = new ProgressService(attemptRepository);
    }

    private static Attempt attempt(long id, String category, int clarity, int structure, int length, LocalDateTime createdAt) {
        Question question = new Question(category, "Question " + id);
        ReflectionTestUtils.setField(question, "id", id);
        Attempt attempt = new Attempt(new User("ana@example.com", "hash", "Ana"), question, "Answer " + id);
        ReflectionTestUtils.setField(attempt, "id", id);
        attempt.setClarityScore(clarity);
        attempt.setStructureScore(structure);
        attempt.setLengthScore(length);
        attempt.setSuggestions("[\"Tip\"]");
        attempt.setBetterAnswer("Better.");
        attempt.setProvider("mock");
        ReflectionTestUtils.setField(attempt, "createdAt", createdAt);
        return attempt;
    }

    @Test
    void emptyHistoryGivesZerosAndEmptyLists() {
        when(attemptRepository.findAllByUserIdWithQuestion(7L)).thenReturn(List.of());

        ProgressResponse progress = progressService.getProgress(7L);

        assertThat(progress.totalAttempts()).isZero();
        assertThat(progress.averageScores().clarity()).isZero();
        assertThat(progress.averageScores().structure()).isZero();
        assertThat(progress.averageScores().length()).isZero();
        assertThat(progress.averageScores().overall()).isZero();
        assertThat(progress.byCategory()).isEmpty();
        assertThat(progress.recentTrend()).isEmpty();
    }

    @Test
    void computesAveragesPerCategoryAndTrend() {
        LocalDateTime base = LocalDateTime.of(2026, 1, 1, 10, 0);
        List<Attempt> attempts = List.of(
                attempt(1L, "Introduction", 6, 6, 6, base),
                attempt(2L, "Introduction", 9, 9, 9, base.plusHours(1)),
                attempt(3L, "Career & Goals", 3, 6, 9, base.plusHours(2)));
        when(attemptRepository.findAllByUserIdWithQuestion(7L)).thenReturn(attempts);

        ProgressResponse progress = progressService.getProgress(7L);

        assertThat(progress.totalAttempts()).isEqualTo(3);
        assertThat(progress.averageScores().clarity()).isEqualTo(6.0);
        assertThat(progress.averageScores().structure()).isEqualTo(7.0);
        assertThat(progress.averageScores().length()).isEqualTo(8.0);
        assertThat(progress.averageScores().overall()).isEqualTo(7.0);

        assertThat(progress.byCategory()).hasSize(2);
        assertThat(progress.byCategory().get(0).category()).isEqualTo("Career & Goals");
        assertThat(progress.byCategory().get(0).attempts()).isEqualTo(1);
        assertThat(progress.byCategory().get(0).clarity()).isEqualTo(3.0);
        assertThat(progress.byCategory().get(0).structure()).isEqualTo(6.0);
        assertThat(progress.byCategory().get(0).length()).isEqualTo(9.0);
        assertThat(progress.byCategory().get(0).overall()).isEqualTo(6.0);

        assertThat(progress.byCategory().get(1).category()).isEqualTo("Introduction");
        assertThat(progress.byCategory().get(1).attempts()).isEqualTo(2);
        assertThat(progress.byCategory().get(1).clarity()).isEqualTo(7.5);
        assertThat(progress.byCategory().get(1).structure()).isEqualTo(7.5);
        assertThat(progress.byCategory().get(1).length()).isEqualTo(7.5);
        assertThat(progress.byCategory().get(1).overall()).isEqualTo(7.5);

        assertThat(progress.recentTrend()).hasSize(3);
        assertThat(progress.recentTrend().get(0).attemptId()).isEqualTo(1L);
        assertThat(progress.recentTrend().get(0).createdAt()).isEqualTo(Instant.parse("2026-01-01T10:00:00Z"));
        assertThat(progress.recentTrend().get(0).overallScore()).isEqualTo(6.0);
        assertThat(progress.recentTrend().get(1).attemptId()).isEqualTo(2L);
        assertThat(progress.recentTrend().get(2).attemptId()).isEqualTo(3L);
        assertThat(progress.recentTrend().get(2).overallScore()).isEqualTo(6.0);
    }

    @Test
    void roundsAveragesToOneDecimal() {
        LocalDateTime base = LocalDateTime.of(2026, 1, 1, 10, 0);
        List<Attempt> attempts = List.of(
                attempt(1L, "Introduction", 8, 7, 9, base),
                attempt(2L, "Introduction", 7, 8, 9, base.plusHours(1)));
        when(attemptRepository.findAllByUserIdWithQuestion(7L)).thenReturn(attempts);

        ProgressResponse progress = progressService.getProgress(7L);

        // clarity (8+7)/2 = 7.5, structure 7.5, length 9.0, overall 24/2/3 = 8.0
        assertThat(progress.averageScores().clarity()).isEqualTo(7.5);
        assertThat(progress.averageScores().structure()).isEqualTo(7.5);
        assertThat(progress.averageScores().length()).isEqualTo(9.0);
        assertThat(progress.averageScores().overall()).isEqualTo(8.0);
    }

    @Test
    void trendKeepsOnlyTheLastTenAttemptsOldestFirst() {
        LocalDateTime base = LocalDateTime.of(2026, 1, 1, 10, 0);
        List<Attempt> attempts = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            attempts.add(attempt(i, "Introduction", 5, 5, 5, base.plusMinutes(i)));
        }
        when(attemptRepository.findAllByUserIdWithQuestion(7L)).thenReturn(attempts);

        ProgressResponse progress = progressService.getProgress(7L);

        assertThat(progress.totalAttempts()).isEqualTo(12);
        assertThat(progress.recentTrend()).hasSize(10);
        assertThat(progress.recentTrend().get(0).attemptId()).isEqualTo(3L);
        assertThat(progress.recentTrend().get(9).attemptId()).isEqualTo(12L);
        assertThat(progress.recentTrend().get(0).createdAt()).isEqualTo(Instant.parse("2026-01-01T10:03:00Z"));
    }
}
