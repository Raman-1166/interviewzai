package com.interviewcoach.dashboard.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.dashboard.dto.DashboardDtos;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {

    private static final Logger log = LoggerFactory.getLogger(DashboardService.class);
    private static final Duration SUMMARY_TTL = Duration.ofMinutes(2);

    private final ObjectProvider<JdbcTemplate> jdbcProvider;
    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final ObjectMapper objectMapper;

    public DashboardService(
            ObjectProvider<JdbcTemplate> jdbcProvider,
            ObjectProvider<StringRedisTemplate> redisProvider,
            ObjectMapper objectMapper
    ) {
        this.jdbcProvider = jdbcProvider;
        this.redisProvider = redisProvider;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public DashboardDtos.DashboardSummaryDto getSummary(UUID userId) {
        String key = cacheKey(userId);
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis != null) {
            try {
                String cached = redis.opsForValue().get(key);
                if (cached != null) {
                    return objectMapper.readValue(cached, DashboardDtos.DashboardSummaryDto.class);
                }
            } catch (Exception ex) {
                log.warn("dashboard_cache_read_failed cause={}", ex.getClass().getSimpleName());
            }
        }

        DashboardDtos.DashboardSummaryDto summary = loadFromDatabase(userId);
        if (redis != null) {
            try {
                Duration ttl = SUMMARY_TTL.plusSeconds(ThreadLocalRandom.current().nextInt(31));
                redis.opsForValue().set(key, objectMapper.writeValueAsString(summary), ttl);
            } catch (Exception ex) {
                log.warn("dashboard_cache_write_failed cause={}", ex.getClass().getSimpleName());
            }
        }
        return summary;
    }

    private DashboardDtos.DashboardSummaryDto loadFromDatabase(UUID userId) {
        JdbcTemplate jdbc = jdbcProvider.getIfAvailable();
        if (jdbc == null) {
            throw new IllegalStateException("JdbcTemplate unavailable for dashboard summary.");
        }

        Counts counts = jdbc.queryForObject("""
                SELECT
                    (SELECT COUNT(*) FROM interview_sessions WHERE user_id = ?) AS total_interviews,
                    (SELECT COUNT(*) FROM interview_sessions WHERE user_id = ? AND status = 'COMPLETED') AS completed_interviews,
                    (SELECT COUNT(*) FROM practice_attempts WHERE user_id = ?) AS total_attempts,
                    (SELECT COUNT(*) FROM answer_evaluations WHERE user_id = ?) AS total_evaluations,
                    (SELECT COUNT(*) FROM bookmarks WHERE user_id = ?) AS bookmarked_count,
                    r.id AS active_resume_id,
                    r.parse_status AS active_resume_status,
                    COALESCE((SELECT COUNT(*) FROM resume_skills rs WHERE rs.resume_id = r.id), 0) AS skill_count,
                    COALESCE((SELECT COUNT(*) FROM resume_projects rp WHERE rp.resume_id = r.id), 0) AS project_count
                FROM (SELECT 1) AS seed
                LEFT JOIN resumes r ON r.user_id = ? AND r.is_active = TRUE
                """,
                (rs, rowNum) -> new Counts(
                        rs.getLong("total_interviews"),
                        rs.getLong("completed_interviews"),
                        rs.getLong("total_attempts"),
                        rs.getLong("total_evaluations"),
                        rs.getLong("bookmarked_count"),
                        rs.getObject("active_resume_id") != null,
                        rs.getLong("skill_count"),
                        rs.getLong("project_count"),
                        rs.getString("active_resume_status")
                ),
                userId, userId, userId, userId, userId, userId);

        AvgRow avgRow = jdbc.queryForObject("""
                SELECT
                    AVG(relevance_score) AS avg_rel,
                    AVG(clarity_score) AS avg_cla,
                    AVG(structure_score) AS avg_str,
                    AVG(length_score) AS avg_len,
                    AVG(resume_consistency_score) AS avg_cons,
                    AVG(overall_score) AS avg_overall,
                    COALESCE(BOOL_OR(is_demo_score), FALSE) AS has_demo
                FROM answer_evaluations
                WHERE user_id = ?
                """,
                (rs, rowNum) -> new AvgRow(
                        scale2(rs.getBigDecimal("avg_rel")),
                        scale2(rs.getBigDecimal("avg_cla")),
                        scale2(rs.getBigDecimal("avg_str")),
                        scale2(rs.getBigDecimal("avg_len")),
                        scale2(rs.getBigDecimal("avg_cons")),
                        scale2(rs.getBigDecimal("avg_overall")),
                        rs.getBoolean("has_demo")
                ),
                userId);

        List<DashboardDtos.TrendPointDto> trend = jdbc.query("""
                SELECT ts, type, item_id, label, overall_score, is_demo_score
                FROM (
                    SELECT s.completed_at AS ts,
                           'INTERVIEW' AS type,
                           s.id AS item_id,
                           s.title AS label,
                           s.overall_score AS overall_score,
                           EXISTS (
                               SELECT 1 FROM interview_turns t
                               JOIN answer_evaluations e ON e.turn_id = t.id
                               WHERE t.session_id = s.id AND e.is_demo_score = TRUE
                           ) AS is_demo_score
                    FROM interview_sessions s
                    WHERE s.user_id = ? AND s.status = 'COMPLETED' AND s.overall_score IS NOT NULL
                    UNION ALL
                    SELECT a.created_at AS ts,
                           'TRAINING' AS type,
                           a.id AS item_id,
                           LEFT(a.question_text, 60) AS label,
                           e.overall_score AS overall_score,
                           e.is_demo_score AS is_demo_score
                    FROM practice_attempts a
                    JOIN answer_evaluations e ON e.attempt_id = a.id
                    WHERE a.user_id = ?
                ) combined
                ORDER BY ts DESC
                LIMIT 12
                """,
                (rs, rowNum) -> {
                    Timestamp ts = rs.getTimestamp("ts");
                    return new DashboardDtos.TrendPointDto(
                            ts == null ? null : ts.toInstant(),
                            rs.getString("type"),
                            rs.getObject("item_id", UUID.class),
                            rs.getString("label"),
                            scale2(rs.getBigDecimal("overall_score")),
                            rs.getBoolean("is_demo_score")
                    );
                },
                userId, userId);

        List<DashboardDtos.CategoryScoreDto> categoryScores = jdbc.query("""
                SELECT category, COUNT(*) AS cnt, AVG(overall_score) AS avg_score
                FROM (
                    SELECT COALESCE(q.category, 'Resume-based') AS category, e.overall_score
                    FROM interview_turns t
                    JOIN answer_evaluations e ON e.turn_id = t.id
                    LEFT JOIN questions q ON q.id = t.question_id
                    WHERE t.user_id = ?
                    UNION ALL
                    SELECT COALESCE(q.category, 'General Practice') AS category, e.overall_score
                    FROM practice_attempts a
                    JOIN answer_evaluations e ON e.attempt_id = a.id
                    LEFT JOIN questions q ON q.id = a.question_id
                    WHERE a.user_id = ?
                ) categorized
                GROUP BY category
                ORDER BY avg_score ASC
                """,
                (rs, rowNum) -> new DashboardDtos.CategoryScoreDto(
                        rs.getString("category"),
                        rs.getLong("cnt"),
                        scale2(rs.getBigDecimal("avg_score"))
                ),
                userId, userId);

        DashboardDtos.DimensionAveragesDto averages = new DashboardDtos.DimensionAveragesDto(
                avgRow.rel(), avgRow.cla(), avgRow.str(), avgRow.len(), avgRow.cons(), avgRow.overall());
        String[] extremes = resolveWeakestAndStrongest(averages);

        return new DashboardDtos.DashboardSummaryDto(
                counts.totalInterviews(),
                counts.completedInterviews(),
                counts.totalAttempts(),
                counts.totalEvaluations(),
                counts.bookmarkedCount(),
                counts.hasActiveResume(),
                counts.skillCount(),
                counts.projectCount(),
                counts.activeResumeStatus(),
                averages,
                extremes[0],
                extremes[1],
                trend,
                categoryScores,
                avgRow.hasDemo()
        );
    }

    public static String[] resolveWeakestAndStrongest(DashboardDtos.DimensionAveragesDto avg) {
        Map<String, BigDecimal> dims = new LinkedHashMap<>();
        if (avg.relevance() != null) dims.put("Relevance", avg.relevance());
        if (avg.clarity() != null) dims.put("Clarity", avg.clarity());
        if (avg.structure() != null) dims.put("Structure", avg.structure());
        if (avg.length() != null) dims.put("Length", avg.length());
        if (avg.resumeConsistency() != null) dims.put("Resume Consistency", avg.resumeConsistency());
        if (dims.isEmpty()) {
            return new String[]{null, null};
        }
        List<Map.Entry<String, BigDecimal>> sorted = dims.entrySet().stream()
                .sorted(Comparator.comparing(Map.Entry::getValue))
                .toList();
        return new String[]{sorted.getFirst().getKey(), sorted.getLast().getKey()};
    }

    private static BigDecimal scale2(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }

    public static String cacheKey(UUID userId) {
        return "dashboard:summary:" + userId;
    }

    private record Counts(
            long totalInterviews,
            long completedInterviews,
            long totalAttempts,
            long totalEvaluations,
            long bookmarkedCount,
            boolean hasActiveResume,
            long skillCount,
            long projectCount,
            String activeResumeStatus
    ) {
    }

    private record AvgRow(
            BigDecimal rel,
            BigDecimal cla,
            BigDecimal str,
            BigDecimal len,
            BigDecimal cons,
            BigDecimal overall,
            boolean hasDemo
    ) {
    }
}
