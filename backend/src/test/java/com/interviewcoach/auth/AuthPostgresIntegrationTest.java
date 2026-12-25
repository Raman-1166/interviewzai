package com.interviewcoach.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.interviewcoach.auth.domain.ConsentType;
import com.interviewcoach.auth.dto.AuthDtos;
import com.interviewcoach.auth.email.MockEmailSender;
import com.interviewcoach.auth.service.AccountDeletionService;
import com.interviewcoach.auth.service.AuthService;
import com.interviewcoach.auth.service.ConsentService;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class AuthPostgresIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private AuthService authService;
    @Autowired
    private ConsentService consentService;
    @Autowired
    private AccountDeletionService deletionService;
    @Autowired
    private MockEmailSender emailSender;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void fullAuthLifecycleAndAccountCascadeDeletionAgainstPostgres() {
        emailSender.clear();
        AuthService.AuthResult reg = authService.register(
                new AuthDtos.RegisterRequest("pg-test@example.com", "StrongPassphrase!9", "PG User"), "JUnit");
        UUID userId = reg.user().id();
        assertThat(reg.user().emailVerified()).isFalse();

        // Verify email via captured mock token
        String verifyToken = emailSender.getSentEmails().getFirst().token();
        authService.verifyEmail(verifyToken);
        assertThat(authService.me(userId).emailVerified()).isTrue();

        // Refresh rotation + reuse detection
        AuthService.AuthResult refreshed = authService.refresh(reg.refreshToken(), "JUnit");
        assertThatThrownBy(() -> authService.refresh(reg.refreshToken(), "JUnit"))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.UNAUTHORIZED);
        assertThatThrownBy(() -> authService.refresh(refreshed.refreshToken(), "JUnit"))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.UNAUTHORIZED);

        // Consent + linked interview evaluation -> account deletion must cascade everything
        consentService.recordConsents(userId, List.of(
                new AuthDtos.ConsentItemRequest(ConsentType.BROWSER_SPEECH_DISCLOSURE, "v1", true)));
        UUID sessionId = UuidV7.generate();
        UUID turnId = UuidV7.generate();
        UUID evalId = UuidV7.generate();
        jdbc.update("INSERT INTO interview_sessions (id, user_id, title, target_question_count) VALUES (?, ?, 'S', 10)",
                sessionId, userId);
        jdbc.update("INSERT INTO interview_turns (id, session_id, user_id, sequence_no, question_text) VALUES (?, ?, ?, 1, 'Q')",
                turnId, sessionId, userId);
        jdbc.update("""
                INSERT INTO answer_evaluations (id, user_id, turn_id, relevance_score, clarity_score,
                    structure_score, length_score, overall_score, is_demo_score, better_answer, ai_provider)
                VALUES (?, ?, ?, 7, 7, 7, 7, 7.00, TRUE, 'better', 'mock')
                """, evalId, userId, turnId);

        deletionService.deleteAccount(userId,
                new AuthDtos.DeleteAccountRequest("StrongPassphrase!9", AccountDeletionService.CONFIRMATION_PHRASE));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE id = ?", Integer.class, userId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM consent_records WHERE user_id = ?", Integer.class, userId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM interview_sessions WHERE id = ?", Integer.class, sessionId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM answer_evaluations WHERE id = ?", Integer.class, evalId)).isZero();
    }
}
