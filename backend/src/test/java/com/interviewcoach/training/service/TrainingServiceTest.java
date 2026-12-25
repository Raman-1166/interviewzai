package com.interviewcoach.training.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.interviewcoach.ai.MockAiProvider;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.evaluation.domain.AnswerEvaluation;
import com.interviewcoach.evaluation.repository.AnswerEvaluationRepository;
import com.interviewcoach.interview.domain.InputMode;
import com.interviewcoach.interview.repository.InterviewTurnRepository;
import com.interviewcoach.question.domain.Question;
import com.interviewcoach.question.domain.QuestionDifficulty;
import com.interviewcoach.question.repository.QuestionRepository;
import com.interviewcoach.resume.service.ResumeService;
import com.interviewcoach.training.domain.PracticeAttempt;
import com.interviewcoach.training.dto.TrainingDtos;
import com.interviewcoach.training.repository.PracticeAttemptRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;

class TrainingServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    @SuppressWarnings("unchecked")
    @Test
    void supportsStandalonePracticeRetryLineageAndScoreDeltaComparison() {
        PracticeAttemptRepository attemptRepo = mock(PracticeAttemptRepository.class);
        AnswerEvaluationRepository evalRepo = mock(AnswerEvaluationRepository.class);
        QuestionRepository questionRepo = mock(QuestionRepository.class);
        InterviewTurnRepository turnRepo = mock(InterviewTurnRepository.class);
        ResumeService resumeService = mock(ResumeService.class);
        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);
        when(redisProvider.getIfAvailable()).thenReturn(null);

        TrainingService service = new TrainingService(
                attemptRepo, evalRepo, questionRepo, turnRepo, resumeService,
                new MockAiProvider(), redisProvider, Clock.fixed(NOW, ZoneOffset.UTC));

        UUID userId = UuidV7.generate();
        UUID qId = UuidV7.generate();
        Question q = new Question(qId, "Behavioural (STAR)", QuestionDifficulty.MEDIUM,
                "Tell me about a difficult problem you solved.", "Use STAR", List.of("star"), null, NOW);
        when(questionRepo.findByIdAndActiveTrue(qId)).thenReturn(Optional.of(q));
        when(attemptRepo.findMaxAttemptNumberByQuestion(userId, qId)).thenReturn(0);

        // Missing all targets rejected
        assertThatThrownBy(() -> service.submitAttempt(userId,
                new TrainingDtos.SubmitAttemptRequest(null, null, null, false, "answer", InputMode.TEXT, 20)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.VALIDATION_ERROR);

        final PracticeAttempt[] savedA1 = new PracticeAttempt[1];
        final AnswerEvaluation[] savedE1 = new AnswerEvaluation[1];
        when(attemptRepo.save(any())).thenAnswer(inv -> {
            PracticeAttempt a = inv.getArgument(0);
            if (savedA1[0] == null) savedA1[0] = a;
            return a;
        });
        when(evalRepo.save(any())).thenAnswer(inv -> {
            AnswerEvaluation e = inv.getArgument(0);
            if (savedE1[0] == null) savedE1[0] = e;
            return e;
        });

        // Attempt 1 (weak, no resume -> resumeConsistencyScore = null, isDemoScore = true)
        TrainingDtos.TrainingAttemptDto first = service.submitAttempt(userId,
                new TrainingDtos.SubmitAttemptRequest(qId, null, null, false,
                        "Um basically I solved it.", InputMode.TEXT, 10));
        assertThat(first.attemptNumber()).isEqualTo(1);
        assertThat(first.evaluation().resumeConsistencyScore()).isNull();
        assertThat(first.evaluation().isDemoScore()).isTrue();

        // Attempt 2 (retry with improved STAR answer)
        when(attemptRepo.findByIdAndUserId(first.id(), userId)).thenReturn(Optional.of(savedA1[0]));
        when(attemptRepo.findMaxAttemptNumberByQuestion(userId, qId)).thenReturn(1);
        when(evalRepo.findByAttemptIdAndUserId(first.id(), userId)).thenReturn(Optional.of(savedE1[0]));

        String improved = "During a critical release, I needed to solve a slow PostgreSQL query causing timeouts. "
                + "First I profiled the slow endpoint and inspected query plans. Then I added a composite index "
                + "and verified performance in staging with realistic load. I coordinated the rollout with my team. "
                + "As a result, response times improved significantly and the release shipped smoothly without downtime.";

        TrainingDtos.TrainingAttemptDto retry = service.submitAttempt(userId,
                new TrainingDtos.SubmitAttemptRequest(null, null, first.id(), false, improved, InputMode.TEXT, 75));
        assertThat(retry.attemptNumber()).isEqualTo(2);
        assertThat(retry.retryOfAttemptId()).isEqualTo(first.id());
        assertThat(retry.evaluation().overallScore()).isGreaterThan(first.evaluation().overallScore());

        // Compare attempt 1 vs attempt 2
        PracticeAttempt retryEntity = new PracticeAttempt(retry.id(), userId, qId, q.getQuestionText(), null, null,
                first.id(), 2, improved, InputMode.TEXT, retry.wordCount(), 75, NOW);
        AnswerEvaluation retryEval = new AnswerEvaluation(retry.evaluation().id(), userId, null, retry.id(),
                (short) retry.evaluation().relevanceScore(), (short) retry.evaluation().clarityScore(),
                (short) retry.evaluation().structureScore(), (short) retry.evaluation().lengthScore(),
                null, retry.evaluation().overallScore(), true, List.of(), List.of(), List.of(), "", "b", "mock", "v1", 1, NOW);
        when(attemptRepo.findByIdAndUserId(retry.id(), userId)).thenReturn(Optional.of(retryEntity));
        when(evalRepo.findByAttemptIdAndUserId(retry.id(), userId)).thenReturn(Optional.of(retryEval));

        TrainingDtos.AttemptComparisonResponse cmp = service.compareAttempts(userId, first.id(), retry.id());
        assertThat(cmp.delta().improved()).isTrue();
        assertThat(cmp.delta().resumeConsistencyDelta()).isNull();
        assertThat(cmp.delta().overallDelta()).isPositive();

        // Delete
        service.deleteAttempt(userId, first.id());
        verify(attemptRepo).delete(eq(savedA1[0]));
    }
}
