package com.interviewcoach.interview.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.interviewcoach.ai.MockAiProvider;
import com.interviewcoach.auth.domain.UserRole;
import com.interviewcoach.auth.repository.ConsentRecordRepository;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.config.AppProperties;
import com.interviewcoach.evaluation.domain.AnswerEvaluation;
import com.interviewcoach.evaluation.repository.AnswerEvaluationRepository;
import com.interviewcoach.interview.domain.InputMode;
import com.interviewcoach.interview.domain.InterviewSession;
import com.interviewcoach.interview.domain.InterviewStatus;
import com.interviewcoach.interview.domain.InterviewTurn;
import com.interviewcoach.interview.domain.ReportStatus;
import com.interviewcoach.interview.domain.TranscriptSource;
import com.interviewcoach.interview.dto.InterviewDtos;
import com.interviewcoach.interview.repository.InterviewSessionRepository;
import com.interviewcoach.interview.repository.InterviewTurnRepository;
import com.interviewcoach.question.repository.QuestionRepository;
import com.interviewcoach.queue.domain.JobType;
import com.interviewcoach.queue.service.JobQueueService;
import com.interviewcoach.resume.service.ResumeService;
import com.interviewcoach.security.EmailVerifiedGuard;
import com.interviewcoach.security.UserPrincipal;
import com.interviewcoach.voice.MockBrowserSpeechRealtimeProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;

class InterviewServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    @SuppressWarnings("unchecked")
    @Test
    void enforcesVerificationConsentStrict10To12CapIncludingFollowUpsAndCompletesWithAsyncReport() {
        InterviewSessionRepository sessionRepo = mock(InterviewSessionRepository.class);
        InterviewTurnRepository turnRepo = mock(InterviewTurnRepository.class);
        AnswerEvaluationRepository evalRepo = mock(AnswerEvaluationRepository.class);
        QuestionRepository questionRepo = mock(QuestionRepository.class);
        ConsentRecordRepository consentRepo = mock(ConsentRecordRepository.class);
        ResumeService resumeService = mock(ResumeService.class);
        JobQueueService queue = mock(JobQueueService.class);
        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);

        when(redisProvider.getIfAvailable()).thenReturn(null);
        when(resumeService.getActive(any())).thenReturn(Optional.empty());
        when(questionRepo.findByActiveTrueOrderByCategoryAscCreatedAtAsc()).thenReturn(List.of());

        AppProperties props = new AppProperties(
                new AppProperties.Jwt("a-very-strong-test-secret-key-with-at-least-32-bytes", 15, 7),
                new AppProperties.Cookie(false, "Lax", "access_token", "refresh_token", "/api/v1/auth"),
                new AppProperties.Cors("http://localhost:3000"),
                new AppProperties.Auth(true, 16, 32, 1, 16384, 1, 24, 30),
                new AppProperties.Storage("local", "./target/test-uploads", 5242880, "", "us-east-1", "", "", ""),
                new AppProperties.Mail("mock", "localhost", 1025, "", "", "no-reply@interviewcoach.local"),
                new AppProperties.RateLimit(false, 10, 120, 10),
                new AppProperties.Swagger(false),
                new AppProperties.Ai("mock", "", "", "", 20, 2, 250),
                new AppProperties.Realtime("mock")
        );

        InterviewService service = new InterviewService(
                sessionRepo, turnRepo, evalRepo, questionRepo, consentRepo, resumeService,
                new MockAiProvider(), new MockBrowserSpeechRealtimeProvider(), queue,
                new EmailVerifiedGuard(props), redisProvider, Clock.fixed(NOW, ZoneOffset.UTC)
        );

        // 1. Unverified user blocked
        UserPrincipal unverified = new UserPrincipal(UuidV7.generate(), "u@e.com", "U", UserRole.USER, false, 0);
        assertThatThrownBy(() -> service.create(unverified, new InterviewDtos.CreateInterviewRequest("Mock", "Eng", 10, true, null)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.EMAIL_NOT_VERIFIED);

        // 2. Capture persisted session, turns, and evaluations in memory
        UserPrincipal user = new UserPrincipal(UuidV7.generate(), "v@e.com", "V", UserRole.USER, true, 0);
        final InterviewSession[] savedSession = new InterviewSession[1];
        List<InterviewTurn> savedTurns = new ArrayList<>();
        List<AnswerEvaluation> savedEvals = new ArrayList<>();

        when(sessionRepo.save(any())).thenAnswer(inv -> {
            savedSession[0] = inv.getArgument(0);
            return savedSession[0];
        });
        when(turnRepo.saveAll(any())).thenAnswer(inv -> {
            Iterable<InterviewTurn> it = inv.getArgument(0);
            if (savedTurns.isEmpty()) {
                it.forEach(savedTurns::add);
            }
            return List.copyOf(savedTurns);
        });
        when(evalRepo.save(any())).thenAnswer(inv -> {
            AnswerEvaluation e = inv.getArgument(0);
            savedEvals.add(e);
            return e;
        });
        when(evalRepo.findByTurnIdInAndUserId(any(), eq(user.id()))).thenAnswer(inv -> List.copyOf(savedEvals));

        InterviewDtos.SessionDetailDto created = service.create(
                user, new InterviewDtos.CreateInterviewRequest("Mock HR", "Backend", 10, true, null));
        UUID sessionId = created.session().id();
        assertThat(created.turns()).hasSize(10);
        assertThat(created.realtimeConfig().capabilities().storesVideo()).isFalse();
        assertThat(created.realtimeConfig().browserSpeechDisclosure()).contains("browser vendor");

        when(sessionRepo.findByIdAndUserIdForUpdate(sessionId, user.id())).thenAnswer(inv -> Optional.of(savedSession[0]));
        when(turnRepo.findBySessionIdAndUserIdOrderBySequenceNoAsc(sessionId, user.id())).thenAnswer(inv -> savedTurns);

        // 3. Cannot answer before consent
        assertThatThrownBy(() -> service.submitAnswer(user.id(), sessionId,
                new InterviewDtos.SubmitAnswerRequest("hello", InputMode.TEXT, TranscriptSource.TYPED, 10)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.CONSENT_REQUIRED);

        // 4. Voice mode requires browser speech vendor disclosure acceptance
        assertThatThrownBy(() -> service.recordConsent(user.id(), sessionId,
                new InterviewDtos.InterviewConsentRequest("v1", true, true, false)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.CONSENT_REQUIRED);

        service.recordConsent(user.id(), sessionId,
                new InterviewDtos.InterviewConsentRequest("v1", true, true, true));
        assertThat(savedSession[0].getStatus()).isEqualTo(InterviewStatus.IN_PROGRESS);

        // 5. Short answer triggers a follow-up, keeping total turns STRICTLY 10 (including follow-ups!)
        InterviewDtos.AnswerSubmissionResponse firstResp = service.submitAnswer(user.id(), sessionId,
                new InterviewDtos.SubmitAnswerRequest("I worked on a feature with my team.", InputMode.VOICE, TranscriptSource.WEB_SPEECH, 15));
        assertThat(firstResp.followUpInserted()).isTrue();
        assertThat(firstResp.evaluatedTurn().evaluation().isDemoScore()).isTrue();
        assertThat(firstResp.nextTurn().parentTurnId()).isEqualTo(firstResp.evaluatedTurn().id());
        assertThat(savedTurns).hasSize(10); // strictly 10 INCLUDING follow-up!

        // 6. Complete remaining 9 turns -> session completes & enqueues SESSION_REPORT
        InterviewDtos.AnswerSubmissionResponse last = firstResp;
        for (int i = 0; i < 9; i++) {
            last = service.submitAnswer(user.id(), sessionId,
                    new InterviewDtos.SubmitAnswerRequest(
                            "During my project I needed to fix latency. First I profiled, then I fixed it. As a result latency dropped.",
                            InputMode.TEXT, TranscriptSource.TYPED, 45));
        }
        assertThat(last.sessionStatus()).isEqualTo(InterviewStatus.COMPLETED);
        assertThat(last.reportStatus()).isEqualTo(ReportStatus.PENDING);
        assertThat(last.sessionOverallScore()).isNotNull();
        assertThat(savedTurns).hasSize(10);
        verify(queue).enqueue(eq(user.id()), eq(JobType.SESSION_REPORT), eq(sessionId), any());
    }
}
