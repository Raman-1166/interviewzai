package com.interviewcoach.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.interviewcoach.common.id.UuidV7;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class SchemaMigrationIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("interview_coach_test")
            .withUsername("test")
            .withPassword("test");

    @BeforeAll
    static void migrate() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @Test
    void createsAll16TablesAndSeeds35Questions() throws SQLException {
        try (Connection c = conn()) {
            assertThat(count(c,
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE'"))
                    .isEqualTo(17); // 16 domain tables + flyway_schema_history
            assertThat(count(c, "SELECT COUNT(*) FROM questions")).isEqualTo(35);
            assertThat(count(c, "SELECT COUNT(*) FROM questions WHERE question_text = 'Tell me about yourself.'")).isEqualTo(1);
        }
    }

    @Test
    void deletingInterviewSessionCascadesTurnsAndAnswerEvaluations() throws SQLException {
        UUID userId = insertUser("session-del@example.com");
        UUID sessionId = insertSession(userId, 10);
        UUID turnId = insertTurn(sessionId, userId, 1);
        UUID evalId = insertEvaluationForTurn(userId, turnId);

        try (Connection c = conn()) {
            assertThat(count(c, "SELECT COUNT(*) FROM answer_evaluations WHERE id = ?", evalId)).isEqualTo(1);
            exec(c, "DELETE FROM interview_sessions WHERE id = ?", sessionId);
            assertThat(count(c, "SELECT COUNT(*) FROM interview_turns WHERE id = ?", turnId)).isZero();
            assertThat(count(c, "SELECT COUNT(*) FROM answer_evaluations WHERE id = ?", evalId)).isZero();
        }
    }

    @Test
    void deletingPracticeAttemptCascadesAnswerEvaluation() throws SQLException {
        UUID userId = insertUser("attempt-del@example.com");
        UUID attemptId = insertAttempt(userId);
        UUID evalId = insertEvaluationForAttempt(userId, attemptId);

        try (Connection c = conn()) {
            assertThat(count(c, "SELECT COUNT(*) FROM answer_evaluations WHERE id = ?", evalId)).isEqualTo(1);
            exec(c, "DELETE FROM practice_attempts WHERE id = ?", attemptId);
            assertThat(count(c, "SELECT COUNT(*) FROM answer_evaluations WHERE id = ?", evalId)).isZero();
        }
    }

    @Test
    void deletingAccountCascadesAllOwnedRowsIncludingEvaluations() throws SQLException {
        UUID userId = insertUser("account-del@example.com");
        UUID resumeId = insertResume(userId, true);
        UUID sessionId = insertSession(userId, 12);
        UUID turnId = insertTurn(sessionId, userId, 1);
        UUID turnEvalId = insertEvaluationForTurn(userId, turnId);
        UUID attemptId = insertAttempt(userId);
        UUID attemptEvalId = insertEvaluationForAttempt(userId, attemptId);

        try (Connection c = conn()) {
            exec(c, "INSERT INTO bookmarks (id, user_id, turn_id) VALUES (?, ?, ?)", UuidV7.generate(), userId, turnId);
            exec(c, "DELETE FROM users WHERE id = ?", userId);
            assertThat(count(c, "SELECT COUNT(*) FROM resumes WHERE id = ?", resumeId)).isZero();
            assertThat(count(c, "SELECT COUNT(*) FROM interview_sessions WHERE id = ?", sessionId)).isZero();
            assertThat(count(c, "SELECT COUNT(*) FROM interview_turns WHERE id = ?", turnId)).isZero();
            assertThat(count(c, "SELECT COUNT(*) FROM practice_attempts WHERE id = ?", attemptId)).isZero();
            assertThat(count(c, "SELECT COUNT(*) FROM answer_evaluations WHERE id IN (?, ?)", turnEvalId, attemptEvalId)).isZero();
            assertThat(count(c, "SELECT COUNT(*) FROM bookmarks WHERE user_id = ?", userId)).isZero();
        }
    }

    @Test
    void enforcesInterviewQuestionCapBetween10And12AndEvaluationXorTarget() throws SQLException {
        UUID userId = insertUser("checks@example.com");
        assertThatThrownBy(() -> insertSession(userId, 9)).isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> insertSession(userId, 13)).isInstanceOf(SQLException.class);

        UUID sessionId = insertSession(userId, 12);
        UUID turnId = insertTurn(sessionId, userId, 12);
        assertThatThrownBy(() -> insertTurn(sessionId, userId, 13)).isInstanceOf(SQLException.class);

        UUID attemptId = insertAttempt(userId);
        try (Connection c = conn()) {
            // Both null must fail
            assertThatThrownBy(() -> exec(c,
                    "INSERT INTO answer_evaluations (id, user_id, relevance_score, clarity_score, structure_score, length_score, overall_score, better_answer, ai_provider) "
                            + "VALUES (?, ?, 7, 7, 7, 7, 7.00, 'better', 'mock')",
                    UuidV7.generate(), userId)).isInstanceOf(SQLException.class);
            // Both set must fail
            assertThatThrownBy(() -> exec(c,
                    "INSERT INTO answer_evaluations (id, user_id, turn_id, attempt_id, relevance_score, clarity_score, structure_score, length_score, overall_score, better_answer, ai_provider) "
                            + "VALUES (?, ?, ?, ?, 7, 7, 7, 7, 7.00, 'better', 'mock')",
                    UuidV7.generate(), userId, turnId, attemptId)).isInstanceOf(SQLException.class);
        }
    }

    @Test
    void enforcesCaseInsensitiveEmailAndSingleActiveResume() throws SQLException {
        UUID userId = insertUser("case@example.com");
        assertThatThrownBy(() -> insertUser("CASE@Example.com")).isInstanceOf(SQLException.class);

        insertResume(userId, true);
        insertResume(userId, false);
        insertResume(userId, false);
        assertThatThrownBy(() -> insertResume(userId, true)).isInstanceOf(SQLException.class);
    }

    private Connection conn() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private UUID insertUser(String email) throws SQLException {
        UUID id = UuidV7.generate();
        try (Connection c = conn()) {
            exec(c, "INSERT INTO users (id, email, password_hash, display_name) VALUES (?, ?, '$argon2id$stub', 'User')", id, email);
        }
        return id;
    }

    private UUID insertResume(UUID userId, boolean active) throws SQLException {
        UUID id = UuidV7.generate();
        try (Connection c = conn()) {
            exec(c,
                    "INSERT INTO resumes (id, user_id, original_filename, content_type, size_bytes, storage_key, sha256, is_active) "
                            + "VALUES (?, ?, 'cv.pdf', 'application/pdf', 1024, ?, ?, ?)",
                    id, userId, id.toString(), "a".repeat(64), active);
        }
        return id;
    }

    private UUID insertSession(UUID userId, int targetCount) throws SQLException {
        UUID id = UuidV7.generate();
        try (Connection c = conn()) {
            exec(c,
                    "INSERT INTO interview_sessions (id, user_id, title, target_question_count) VALUES (?, ?, 'Mock HR', ?)",
                    id, userId, targetCount);
        }
        return id;
    }

    private UUID insertTurn(UUID sessionId, UUID userId, int seq) throws SQLException {
        UUID id = UuidV7.generate();
        try (Connection c = conn()) {
            exec(c,
                    "INSERT INTO interview_turns (id, session_id, user_id, sequence_no, question_text) VALUES (?, ?, ?, ?, 'Tell me about yourself.')",
                    id, sessionId, userId, seq);
        }
        return id;
    }

    private UUID insertAttempt(UUID userId) throws SQLException {
        UUID id = UuidV7.generate();
        try (Connection c = conn()) {
            exec(c,
                    "INSERT INTO practice_attempts (id, user_id, question_text, answer_text, word_count) VALUES (?, ?, 'Why us?', 'Because...', 1)",
                    id, userId);
        }
        return id;
    }

    private UUID insertEvaluationForTurn(UUID userId, UUID turnId) throws SQLException {
        UUID id = UuidV7.generate();
        try (Connection c = conn()) {
            exec(c,
                    "INSERT INTO answer_evaluations (id, user_id, turn_id, relevance_score, clarity_score, structure_score, length_score, resume_consistency_score, overall_score, is_demo_score, better_answer, ai_provider) "
                            + "VALUES (?, ?, ?, 7, 8, 7, 8, 7, 7.40, TRUE, 'Improved answer', 'mock')",
                    id, userId, turnId);
        }
        return id;
    }

    private UUID insertEvaluationForAttempt(UUID userId, UUID attemptId) throws SQLException {
        UUID id = UuidV7.generate();
        try (Connection c = conn()) {
            exec(c,
                    "INSERT INTO answer_evaluations (id, user_id, attempt_id, relevance_score, clarity_score, structure_score, length_score, overall_score, is_demo_score, better_answer, ai_provider) "
                            + "VALUES (?, ?, ?, 8, 8, 8, 8, 8.00, TRUE, 'Improved answer', 'mock')",
                    id, userId, attemptId);
        }
        return id;
    }

    private static void exec(Connection c, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            ps.executeUpdate();
        }
    }

    private static int count(Connection c, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }
}
