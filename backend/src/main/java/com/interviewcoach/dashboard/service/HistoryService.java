package com.interviewcoach.dashboard.service;

import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.dashboard.dto.DashboardDtos;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Unified paginated history across interview sessions and training attempts using
 * strictly parameterized SQL with escaped LIKE wildcards and bounded page sizes.
 */
@Service
public class HistoryService {

    private static final int MAX_PAGE_SIZE = 50;

    private final ObjectProvider<JdbcTemplate> jdbcProvider;

    public HistoryService(ObjectProvider<JdbcTemplate> jdbcProvider) {
        this.jdbcProvider = jdbcProvider;
    }

    @Transactional(readOnly = true)
    public PageResponse<DashboardDtos.HistoryItemDto> search(
            UUID userId,
            String query,
            String type,
            BigDecimal minScore,
            int page,
            int size
    ) {
        JdbcTemplate jdbc = jdbcProvider.getIfAvailable();
        if (jdbc == null) {
            throw new IllegalStateException("JdbcTemplate unavailable for history search.");
        }
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        String safeType = normalizeType(type);
        String likePattern = (query == null || query.isBlank()) ? null : "%" + escapeLike(query.trim().toLowerCase(Locale.ROOT)) + "%";

        String baseCte = """
                WITH unified AS (
                    SELECT s.id,
                           'INTERVIEW' AS type,
                           s.title AS title,
                           COALESCE(s.target_role, 'Mock HR Interview') AS subtitle,
                           s.status AS status,
                           s.overall_score AS overall_score,
                           EXISTS (
                               SELECT 1 FROM interview_turns t
                               JOIN answer_evaluations e ON e.turn_id = t.id
                               WHERE t.session_id = s.id AND e.is_demo_score = TRUE
                           ) AS is_demo_score,
                           s.created_at AS created_at
                    FROM interview_sessions s
                    WHERE s.user_id = ?
                    UNION ALL
                    SELECT a.id,
                           'TRAINING' AS type,
                           a.question_text AS title,
                           ('Attempt #' || a.attempt_number) AS subtitle,
                           'EVALUATED' AS status,
                           e.overall_score AS overall_score,
                           e.is_demo_score AS is_demo_score,
                           a.created_at AS created_at
                    FROM practice_attempts a
                    LEFT JOIN answer_evaluations e ON e.attempt_id = a.id
                    WHERE a.user_id = ?
                )
                """;

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        params.add(userId);
        params.add(userId);
        if (safeType != null) {
            where.append(" AND type = ? ");
            params.add(safeType);
        }
        if (likePattern != null) {
            where.append(" AND LOWER(title) LIKE ? ESCAPE '\\' ");
            params.add(likePattern);
        }
        if (minScore != null) {
            where.append(" AND overall_score >= ? ");
            params.add(minScore);
        }

        Long totalObj = jdbc.queryForObject(
                baseCte + " SELECT COUNT(*) FROM unified " + where,
                Long.class,
                params.toArray()
        );
        long total = totalObj == null ? 0L : totalObj;

        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add((long) safePage * safeSize);

        List<DashboardDtos.HistoryItemDto> items = jdbc.query(
                baseCte + " SELECT id, type, title, subtitle, status, overall_score, is_demo_score, created_at FROM unified "
                        + where + " ORDER BY created_at DESC LIMIT ? OFFSET ? ",
                (rs, rowNum) -> {
                    BigDecimal score = rs.getBigDecimal("overall_score");
                    Timestamp ts = rs.getTimestamp("created_at");
                    return new DashboardDtos.HistoryItemDto(
                            rs.getObject("id", UUID.class),
                            rs.getString("type"),
                            rs.getString("title"),
                            rs.getString("subtitle"),
                            rs.getString("status"),
                            score == null ? null : score.setScale(2, RoundingMode.HALF_UP),
                            rs.getBoolean("is_demo_score"),
                            ts == null ? null : ts.toInstant()
                    );
                },
                pageParams.toArray()
        );

        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PageResponse<>(
                items,
                safePage,
                safeSize,
                total,
                totalPages,
                (safePage + 1) < totalPages,
                safePage > 0
        );
    }

    public static String escapeLike(String input) {
        return input
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private static String normalizeType(String type) {
        if (type == null || type.isBlank()) {
            return null;
        }
        String upper = type.trim().toUpperCase(Locale.ROOT);
        return ("INTERVIEW".equals(upper) || "TRAINING".equals(upper)) ? upper : null;
    }
}
