package com.interviewcoach.interview;

import static org.assertj.core.api.Assertions.assertThat;

import com.interviewcoach.auth.domain.UserRole;
import com.interviewcoach.auth.dto.AuthDtos;
import com.interviewcoach.auth.email.MockEmailSender;
import com.interviewcoach.auth.service.AuthService;
import com.interviewcoach.interview.domain.InputMode;
import com.interviewcoach.interview.domain.TranscriptSource;
import com.interviewcoach.interview.dto.InterviewDtos;
import com.interviewcoach.interview.service.InterviewService;
import com.interviewcoach.security.UserPrincipal;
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
class InterviewPostgresIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private AuthService authService;
    @Autowired
    private MockEmailSender emailSender;
    @Autowired
    private InterviewService interviewService;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void deletingInterviewSessionCascadesTurnsAndLinkedAnswerEvaluations() {
        emailSender.clear();
        AuthService.AuthResult reg = authService.register(
                new AuthDtos.RegisterRequest("interview-pg@example.com", "StrongPassphrase!1", "PG Int"), "JUnit");
        authService.verifyEmail(emailSender.getSentEmails().getFirst().token());
        UUID userId = reg.user().id();
        UserPrincipal principal = new UserPrincipal(userId, reg.user().email(), "PG Int", UserRole.USER, true, 0);

        InterviewDtos.SessionDetailDto created = interviewService.create(
                principal, new InterviewDtos.CreateInterviewRequest("Test", "Eng", 10, true, null));
        UUID sessionId = created.session().id();
        interviewService.recordConsent(userId, sessionId,
                new InterviewDtos.InterviewConsentRequest("v1", true, true, true));
        InterviewDtos.AnswerSubmissionResponse resp = interviewService.submitAnswer(userId, sessionId,
                new InterviewDtos.SubmitAnswerRequest("I worked on a Java service.", InputMode.VOICE, TranscriptSource.WEB_SPEECH, 20));
        UUID evalId = resp.evaluatedTurn().evaluation().id();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM interview_turns WHERE session_id = ?", Integer.class, sessionId))
                .isEqualTo(10);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM answer_evaluations WHERE id = ?", Integer.class, evalId))
                .isEqualTo(1);

        interviewService.delete(userId, sessionId);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM interview_turns WHERE session_id = ?", Integer.class, sessionId))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM answer_evaluations WHERE id = ?", Integer.class, evalId))
                .isZero();
    }
}
