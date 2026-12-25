package com.interviewcoach.interview.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.ai.AiModels;
import com.interviewcoach.ai.AiProvider;
import com.interviewcoach.evaluation.domain.AnswerEvaluation;
import com.interviewcoach.evaluation.repository.AnswerEvaluationRepository;
import com.interviewcoach.interview.domain.InterviewSession;
import com.interviewcoach.interview.domain.InterviewTurn;
import com.interviewcoach.interview.repository.InterviewSessionRepository;
import com.interviewcoach.interview.repository.InterviewTurnRepository;
import com.interviewcoach.queue.domain.BackgroundJob;
import com.interviewcoach.queue.domain.JobType;
import com.interviewcoach.queue.service.JobHandler;
import com.interviewcoach.resume.service.ResumeService;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class SessionReportJobHandler implements JobHandler {

    private static final Logger log = LoggerFactory.getLogger(SessionReportJobHandler.class);
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final InterviewSessionRepository sessionRepository;
    private final InterviewTurnRepository turnRepository;
    private final AnswerEvaluationRepository evaluationRepository;
    private final ResumeService resumeService;
    private final AiProvider aiProvider;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final Clock clock;

    public SessionReportJobHandler(
            InterviewSessionRepository sessionRepository,
            InterviewTurnRepository turnRepository,
            AnswerEvaluationRepository evaluationRepository,
            ResumeService resumeService,
            AiProvider aiProvider,
            ObjectMapper objectMapper,
            ObjectProvider<StringRedisTemplate> redisProvider,
            Clock clock
    ) {
        this.sessionRepository = sessionRepository;
        this.turnRepository = turnRepository;
        this.evaluationRepository = evaluationRepository;
        this.resumeService = resumeService;
        this.aiProvider = aiProvider;
        this.objectMapper = objectMapper;
        this.redisProvider = redisProvider;
        this.clock = clock;
    }

    @Override
    public JobType jobType() {
        return JobType.SESSION_REPORT;
    }

    @Override
    @Transactional
    public void handle(BackgroundJob job) {
        UUID sessionId = job.getResourceId();
        UUID userId = job.getUserId();
        if (sessionId == null || userId == null) {
            return;
        }
        Optional<InterviewSession> sessionOpt = sessionRepository.findByIdAndUserId(sessionId, userId);
        if (sessionOpt.isEmpty()) {
            return;
        }
        InterviewSession session = sessionOpt.get();
        session.markReportProcessing(clock.instant());
        sessionRepository.save(session);

        List<InterviewTurn> turns = turnRepository.findBySessionIdAndUserIdOrderBySequenceNoAsc(sessionId, userId);
        List<UUID> turnIds = turns.stream().map(InterviewTurn::getId).toList();
        Map<UUID, AnswerEvaluation> evalsByTurn = turnIds.isEmpty()
                ? Map.of()
                : evaluationRepository.findByTurnIdInAndUserId(turnIds, userId).stream()
                        .collect(Collectors.toMap(AnswerEvaluation::getTurnId, Function.identity()));

        List<AiModels.ReportTurnSummary> summaries = turns.stream()
                .filter(t -> evalsByTurn.containsKey(t.getId()))
                .map(t -> {
                    AnswerEvaluation e = evalsByTurn.get(t.getId());
                    return new AiModels.ReportTurnSummary(
                            t.getQuestionText(),
                            e.getRelevanceScore(),
                            e.getClarityScore(),
                            e.getStructureScore(),
                            e.getLengthScore(),
                            e.getResumeConsistencyScore() == null ? null : e.getResumeConsistencyScore().intValue(),
                            e.getOverallScore().doubleValue()
                    );
                })
                .toList();

        AiModels.ResumeContext resumeCtx = resumeService.getActiveAiContext(userId).orElse(null);
        AiModels.SessionReport report = aiProvider.generateSessionReport(session.getTargetRole(), summaries, resumeCtx);
        Map<String, Object> reportMap = objectMapper.convertValue(report, MAP_TYPE);

        session.markReportCompleted(reportMap, clock.instant());
        sessionRepository.save(session);
        evictDashboard(userId);
        log.info("session_report_completed sessionId={} isDemo={}", sessionId, report.isDemoReport());
    }

    private void evictDashboard(UUID userId) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            redis.delete("dashboard:summary:" + userId);
        } catch (RuntimeException ex) {
            log.warn("dashboard_cache_evict_failed cause={}", ex.getClass().getSimpleName());
        }
    }
}
