package com.interviewcoach.training;

import static org.assertj.core.api.Assertions.assertThat;

import com.interviewcoach.auth.dto.AuthDtos;
import com.interviewcoach.auth.service.AuthService;
import com.interviewcoach.interview.domain.InputMode;
import com.interviewcoach.question.service.QuestionService;
import com.interviewcoach.training.dto.TrainingDtos;
import com.interviewcoach.training.service.TrainingService;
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
class TrainingPostgresIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private AuthService authService;
    @Autowired
    private QuestionService questionService;
    @Autowired
    private TrainingService trainingService;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void deletingPracticeAttemptCascadesLinkedAnswerEvaluation() {
        UUID userId = authService.register(
                new AuthDtos.RegisterRequest("train-pg@example.com", "StrongPassphrase!1", "Train"), "JUnit")
                .user().id();
        UUID qId = questionService.listActiveQuestions(null, null, null, 0, 1).items().getFirst().id();

        TrainingDtos.TrainingAttemptDto attempt = trainingService.submitAttempt(userId,
                new TrainingDtos.SubmitAttemptRequest(qId, null, null, false, "First attempt answer.", InputMode.TEXT, 20));
        UUID evalId = attempt.evaluation().id();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM answer_evaluations WHERE id = ?", Integer.class, evalId))
                .isEqualTo(1);
        trainingService.deleteAttempt(userId, attempt.id());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM answer_evaluations WHERE id = ?", Integer.class, evalId))
                .isZero();
    }
}
