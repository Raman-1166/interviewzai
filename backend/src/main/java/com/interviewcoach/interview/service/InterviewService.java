package com.interviewcoach.interview.service;

import com.interviewcoach.ai.AiModels;
import com.interviewcoach.ai.AiProvider;
import com.interviewcoach.auth.domain.ConsentRecord;
import com.interviewcoach.auth.domain.ConsentType;
import com.interviewcoach.auth.repository.ConsentRecordRepository;
import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.evaluation.domain.AnswerEvaluation;
import com.interviewcoach.evaluation.repository.AnswerEvaluationRepository;
import com.interviewcoach.interview.domain.InterviewSession;
import com.interviewcoach.interview.domain.InterviewStatus;
import com.interviewcoach.interview.domain.InterviewTurn;
import com.interviewcoach.interview.domain.TurnStatus;
import com.interviewcoach.interview.dto.InterviewDtos;
import com.interviewcoach.interview.repository.InterviewSessionRepository;
import com.interviewcoach.interview.repository.InterviewTurnRepository;
import com.interviewcoach.question.domain.Question;
import com.interviewcoach.question.repository.QuestionRepository;
import com.interviewcoach.queue.domain.JobType;
import com.interviewcoach.queue.service.JobQueueService;
import com.interviewcoach.resume.service.ResumeService;
import com.interviewcoach.security.EmailVerifiedGuard;
import com.interviewcoach.security.UserPrincipal;
import com.interviewcoach.voice.RealtimeInterviewProvider;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InterviewService {

    private static final Logger log = LoggerFactory.getLogger(InterviewService.class);
    private static final int MAX_PAGE_SIZE = 50;

    private final InterviewSessionRepository sessionRepository;
    private final InterviewTurnRepository turnRepository;
    private final AnswerEvaluationRepository evaluationRepository;
    private final QuestionRepository questionRepository;
    private final ConsentRecordRepository consentRepository;
    private final ResumeService resumeService;
    private final AiProvider aiProvider;
    private final RealtimeInterviewProvider realtimeProvider;
    private final JobQueueService jobQueueService;
    private final EmailVerifiedGuard emailVerifiedGuard;
    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final Clock clock;

    public InterviewService(
            InterviewSessionRepository sessionRepository,
            InterviewTurnRepository turnRepository,
            AnswerEvaluationRepository evaluationRepository,
            QuestionRepository questionRepository,
            ConsentRecordRepository consentRepository,
            ResumeService resumeService,
            AiProvider aiProvider,
            RealtimeInterviewProvider realtimeProvider,
            JobQueueService jobQueueService,
            EmailVerifiedGuard emailVerifiedGuard,
            ObjectProvider<StringRedisTemplate> redisProvider,
            Clock clock
    ) {
        this.sessionRepository = sessionRepository;
        this.turnRepository = turnRepository;
        this.evaluationRepository = evaluationRepository;
        this.questionRepository = questionRepository;
        this.consentRepository = consentRepository;
        this.resumeService = resumeService;
        this.aiProvider = aiProvider;
        this.realtimeProvider = realtimeProvider;
        this.jobQueueService = jobQueueService;
        this.emailVerifiedGuard = emailVerifiedGuard;
        this.redisProvider = redisProvider;
        this.clock = clock;
    }

    @Transactional
    public InterviewDtos.SessionDetailDto create(UserPrincipal principal, InterviewDtos.CreateInterviewRequest request) {
        // Decision 3: unverified accounts may log in, but cannot start interviews.
        emailVerifiedGuard.requireVerified(principal);
        int count = Math.clamp(request.questionCount(), 10, 12);

        UUID resumeId = null;
        AiModels.ResumeContext resumeCtx = null;
        if (request.resumeId() != null) {
            var detail = resumeService.get(principal.id(), request.resumeId());
            resumeId = detail.id();
            resumeCtx = toAiContext(detail);
        } else {
            var activeOpt = resumeService.getActive(principal.id());
            if (activeOpt.isPresent()) {
                resumeId = activeOpt.get().id();
                resumeCtx = toAiContext(activeOpt.get());
            }
        }

        List<Question> bankEntities = questionRepository.findByActiveTrueOrderByCategoryAscCreatedAtAsc();
        List<AiModels.BankQuestionPrompt> bankPrompts = bankEntities.stream()
                .map(q -> new AiModels.BankQuestionPrompt(q.getId(), q.getCategory(), q.getQuestionText(), q.getEvaluationHint()))
                .toList();

        List<AiModels.GeneratedQuestion> generated = aiProvider.generateInterviewQuestions(
                resumeCtx, bankPrompts, trimToNull(request.targetRole()), count);
        if (generated.size() > 12) {
            generated = generated.subList(0, 12);
        }

        Instant now = clock.instant();
        String title = (request.title() != null && !request.title().isBlank())
                ? request.title().trim()
                : (request.targetRole() != null && !request.targetRole().isBlank()
                        ? "HR Interview — " + request.targetRole().trim()
                        : "AI HR Mock Interview");

        InterviewSession session = new InterviewSession(
                UuidV7.generate(),
                principal.id(),
                resumeId,
                truncate(title, 160),
                trimToNull(request.targetRole()),
                (short) generated.size(),
                request.voiceEnabled(),
                realtimeProvider.providerName(),
                aiProvider.providerName(),
                now
        );
        sessionRepository.save(session);

        List<InterviewTurn> turns = new ArrayList<>(generated.size());
        for (int i = 0; i < generated.size(); i++) {
            AiModels.GeneratedQuestion g = generated.get(i);
            TurnStatus status = i == 0 ? TurnStatus.ASKED : TurnStatus.PENDING;
            InterviewTurn turn = new InterviewTurn(
                    UuidV7.generate(),
                    session.getId(),
                    principal.id(),
                    g.questionId(),
                    (short) (i + 1),
                    g.resumeBased(),
                    g.resumeRefType(),
                    g.resumeRefLabel(),
                    truncate(g.questionText(), 800),
                    status,
                    now
            );
            turns.add(turn);
        }
        turnRepository.saveAll(turns);
        evictDashboard(principal.id());

        return new InterviewDtos.SessionDetailDto(
                toSummaryDto(session),
                realtimeProvider.createClientSessionConfig(session.getId(), principal.id()),
                turns.stream().map(t -> toTurnDto(t, null)).toList()
        );
    }

    @Transactional
    public InterviewDtos.SessionDetailDto recordConsent(
            UUID userId,
            UUID sessionId,
            InterviewDtos.InterviewConsentRequest request
    ) {
        InterviewSession session = sessionRepository.findByIdAndUserIdForUpdate(sessionId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Interview session not found."));
        if (session.getStatus() != InterviewStatus.CREATED) {
            throw new ApiException(ErrorCode.CONFLICT, "Consent has already been recorded for this session.");
        }
        if (!request.aiEvaluationAccepted()) {
            throw new ApiException(ErrorCode.CONSENT_REQUIRED, "AI evaluation consent is required to start the interview.");
        }
        if (session.isVoiceEnabled() && (!request.voiceRecordingAccepted() || !request.browserSpeechDisclosureAccepted())) {
            throw new ApiException(ErrorCode.CONSENT_REQUIRED,
                    "Voice recording consent and browser speech vendor disclosure acceptance are required for voice mode.");
        }

        Instant now = clock.instant();
        String version = request.consentVersion().trim();
        ConsentRecord aiConsent = new ConsentRecord(UuidV7.generate(), userId, ConsentType.AI_EVALUATION, version, true, now);
        consentRepository.save(aiConsent);
        if (session.isVoiceEnabled()) {
            consentRepository.save(new ConsentRecord(UuidV7.generate(), userId, ConsentType.VOICE_RECORDING, version, true, now));
            consentRepository.save(new ConsentRecord(UuidV7.generate(), userId, ConsentType.BROWSER_SPEECH_DISCLOSURE, version, true, now));
        }

        session.grantConsentAndStart(aiConsent.getId(), session.isVoiceEnabled(), now);
        sessionRepository.save(session);
        return buildDetail(userId, session);
    }

    @Transactional(readOnly = true)
    public PageResponse<InterviewDtos.SessionSummaryDto> list(
            UUID userId,
            String query,
            InterviewStatus status,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        Specification<InterviewSession> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("userId"), userId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (query != null && !query.isBlank()) {
                String pattern = "%" + query.trim().toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                predicates.add(cb.like(cb.lower(root.get("title")), pattern, '\\'));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<InterviewSession> result = sessionRepository.findAll(
                spec, PageRequest.of(safePage, safeSize, Sort.by(Sort.Order.desc("createdAt"))));
        return PageResponse.from(result.map(InterviewService::toSummaryDto));
    }

    @Transactional(readOnly = true)
    public InterviewDtos.SessionDetailDto get(UUID userId, UUID sessionId) {
        InterviewSession session = sessionRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Interview session not found."));
        return buildDetail(userId, session);
    }

    @Transactional
    public InterviewDtos.AnswerSubmissionResponse submitAnswer(
            UUID userId,
            UUID sessionId,
            InterviewDtos.SubmitAnswerRequest request
    ) {
        InterviewSession session = sessionRepository.findByIdAndUserIdForUpdate(sessionId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Interview session not found."));
        if (session.getStatus() == InterviewStatus.CREATED) {
            throw new ApiException(ErrorCode.CONSENT_REQUIRED, "Please accept interview consent before answering.");
        }
        if (session.getStatus() != InterviewStatus.IN_PROGRESS) {
            throw new ApiException(ErrorCode.CONFLICT, "This interview session is no longer accepting answers.");
        }

        List<InterviewTurn> turns = turnRepository.findBySessionIdAndUserIdOrderBySequenceNoAsc(sessionId, userId);
        int currentIndex = findCurrentAskedIndex(turns);
        if (currentIndex < 0) {
            throw new ApiException(ErrorCode.CONFLICT, "No active question waiting for an answer.");
        }
        InterviewTurn current = turns.get(currentIndex);
        String answer = request.answerText().trim();
        int wordCount = countWords(answer);
        Instant now = clock.instant();

        boolean hasResume = session.getResumeId() != null;
        AiModels.ResumeContext resumeCtx = hasResume ? resolveResumeContext(userId, session.getResumeId()) : null;

        AiModels.EvaluationResult evalResult = aiProvider.evaluateAnswer(new AiModels.EvaluationRequest(
                current.getQuestionText(),
                null,
                answer,
                request.durationSeconds(),
                hasResume,
                resumeCtx
        ));

        current.recordAnswer(answer, request.inputMode(), request.transcriptSource(), wordCount, request.durationSeconds(), now);
        turnRepository.save(current);

        AnswerEvaluation evaluation = new AnswerEvaluation(
                UuidV7.generate(),
                userId,
                current.getId(),
                null,
                (short) evalResult.relevanceScore(),
                (short) evalResult.clarityScore(),
                (short) evalResult.structureScore(),
                (short) evalResult.lengthScore(),
                evalResult.resumeConsistencyScore() == null ? null : evalResult.resumeConsistencyScore().shortValue(),
                BigDecimal.valueOf(evalResult.overallScore()).setScale(2, RoundingMode.HALF_UP),
                evalResult.isDemoScore(),
                evalResult.strengths(),
                evalResult.improvementTips(),
                evalResult.missingStarParts(),
                evalResult.consistencyNotes(),
                evalResult.betterAnswer(),
                evalResult.aiProvider(),
                evalResult.aiModel(),
                evalResult.latencyMs(),
                now
        );
        evaluationRepository.save(evaluation);
        session.incrementAnswered(now);

        // Enforce strict 10-12 question cap INCLUDING follow-ups by replacing the trailing
        // unasked core question slot whenever a follow-up is inserted.
        boolean followUpInserted = false;
        InterviewTurn nextTurn = null;
        int nextIndex = currentIndex + 1;
        if (nextIndex < turns.size()) {
            int existingFollowUps = (int) turns.stream().filter(t -> t.getFollowupDepth() > 0).count();
            int remainingBudget = session.getMaxTotalFollowups() - existingFollowUps;
            boolean canFollowUp = current.getFollowupDepth() < session.getMaxFollowupsPerQuestion() && remainingBudget > 0;

            if (canFollowUp) {
                AiModels.FollowUpDecision decision = aiProvider.generateFollowUp(new AiModels.FollowUpRequest(
                        current.getQuestionText(), answer, resumeCtx, session.getTargetRole(), remainingBudget));
                if (decision.shouldFollowUp() && decision.followUpQuestion() != null && !decision.followUpQuestion().isBlank()) {
                    // Shift prompts right from tail down to nextIndex + 1 (drops old trailing unasked core question).
                    for (int i = turns.size() - 1; i > nextIndex; i--) {
                        turns.get(i).copyPromptFrom(turns.get(i - 1));
                    }
                    InterviewTurn slot = turns.get(nextIndex);
                    slot.overwriteAsFollowUp(
                            current.getId(),
                            (short) (current.getFollowupDepth() + 1),
                            truncate(decision.followUpQuestion().trim(), 800),
                            decision.focusArea(),
                            now
                    );
                    turnRepository.saveAll(turns.subList(nextIndex, turns.size()));
                    nextTurn = slot;
                    followUpInserted = true;
                }
            }
            if (!followUpInserted) {
                nextTurn = turns.get(nextIndex);
                nextTurn.markAsked(now);
                turnRepository.save(nextTurn);
            }
        } else {
            completeSession(session, turns, userId, now);
        }

        sessionRepository.save(session);
        evictDashboard(userId);

        return new InterviewDtos.AnswerSubmissionResponse(
                toTurnDto(current, toEvalDto(evaluation)),
                followUpInserted,
                nextTurn == null ? null : toTurnDto(nextTurn, null),
                session.getStatus(),
                session.getReportStatus(),
                session.getOverallScore()
        );
    }

    @Transactional
    public InterviewDtos.AnswerSubmissionResponse skipCurrent(UUID userId, UUID sessionId) {
        InterviewSession session = sessionRepository.findByIdAndUserIdForUpdate(sessionId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Interview session not found."));
        if (session.getStatus() != InterviewStatus.IN_PROGRESS) {
            throw new ApiException(ErrorCode.CONFLICT, "Interview session is not in progress.");
        }
        List<InterviewTurn> turns = turnRepository.findBySessionIdAndUserIdOrderBySequenceNoAsc(sessionId, userId);
        int currentIndex = findCurrentAskedIndex(turns);
        if (currentIndex < 0) {
            throw new ApiException(ErrorCode.CONFLICT, "No active question to skip.");
        }
        Instant now = clock.instant();
        InterviewTurn current = turns.get(currentIndex);
        current.markSkipped(now);
        turnRepository.save(current);

        InterviewTurn nextTurn = null;
        if (currentIndex + 1 < turns.size()) {
            nextTurn = turns.get(currentIndex + 1);
            nextTurn.markAsked(now);
            turnRepository.save(nextTurn);
        } else {
            completeSession(session, turns, userId, now);
        }
        sessionRepository.save(session);
        evictDashboard(userId);

        return new InterviewDtos.AnswerSubmissionResponse(
                toTurnDto(current, null),
                false,
                nextTurn == null ? null : toTurnDto(nextTurn, null),
                session.getStatus(),
                session.getReportStatus(),
                session.getOverallScore()
        );
    }

    @Transactional
    public InterviewDtos.SessionSummaryDto abandon(UUID userId, UUID sessionId) {
        InterviewSession session = sessionRepository.findByIdAndUserIdForUpdate(sessionId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Interview session not found."));
        if (session.getStatus() == InterviewStatus.COMPLETED) {
            throw new ApiException(ErrorCode.CONFLICT, "Completed sessions cannot be abandoned.");
        }
        session.abandon(clock.instant());
        sessionRepository.save(session);
        evictDashboard(userId);
        return toSummaryDto(session);
    }

    @Transactional(readOnly = true)
    public InterviewDtos.ReportResponse getReport(UUID userId, UUID sessionId) {
        InterviewSession session = sessionRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Interview session not found."));
        return new InterviewDtos.ReportResponse(session.getId(), session.getReportStatus(), session.getReportJson());
    }

    @Transactional
    public void delete(UUID userId, UUID sessionId) {
        InterviewSession session = sessionRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Interview session not found."));
        List<String> audioKeys = turnRepository.findBySessionIdAndUserIdOrderBySequenceNoAsc(sessionId, userId).stream()
                .map(InterviewTurn::getAudioStorageKey)
                .filter(k -> k != null && !k.isBlank())
                .toList();
        if (!audioKeys.isEmpty()) {
            jobQueueService.enqueue(null, JobType.STORAGE_CLEANUP, sessionId, Map.of("storageKeys", audioKeys));
        }
        // Deleting interview_sessions cascades to interview_turns -> answer_evaluations & bookmarks.
        sessionRepository.delete(session);
        evictDashboard(userId);
    }

    private void completeSession(InterviewSession session, List<InterviewTurn> turns, UUID userId, Instant now) {
        List<UUID> turnIds = turns.stream().map(InterviewTurn::getId).toList();
        List<AnswerEvaluation> evals = evaluationRepository.findByTurnIdInAndUserId(turnIds, userId);
        if (evals.isEmpty()) {
            session.complete(null, null, null, null, null, null, now);
        } else {
            BigDecimal overall = avg(evals.stream().map(e -> e.getOverallScore().doubleValue()).toList());
            BigDecimal rel = avg(evals.stream().map(e -> (double) e.getRelevanceScore()).toList());
            BigDecimal cla = avg(evals.stream().map(e -> (double) e.getClarityScore()).toList());
            BigDecimal str = avg(evals.stream().map(e -> (double) e.getStructureScore()).toList());
            BigDecimal len = avg(evals.stream().map(e -> (double) e.getLengthScore()).toList());
            List<Double> consValues = evals.stream()
                    .filter(e -> e.getResumeConsistencyScore() != null)
                    .map(e -> (double) e.getResumeConsistencyScore())
                    .toList();
            BigDecimal cons = consValues.isEmpty() ? null : avg(consValues);
            session.complete(overall, rel, cla, str, len, cons, now);
        }
        jobQueueService.enqueue(userId, JobType.SESSION_REPORT, session.getId(), Map.of("sessionId", session.getId().toString()));
        log.info("interview_session_completed sessionId={} answered={}", session.getId(), session.getAnsweredCount());
    }

    private InterviewDtos.SessionDetailDto buildDetail(UUID userId, InterviewSession session) {
        List<InterviewTurn> turns = turnRepository.findBySessionIdAndUserIdOrderBySequenceNoAsc(session.getId(), userId);
        List<UUID> turnIds = turns.stream().map(InterviewTurn::getId).toList();
        Map<UUID, AnswerEvaluation> evalsByTurn = turnIds.isEmpty()
                ? Map.of()
                : evaluationRepository.findByTurnIdInAndUserId(turnIds, userId).stream()
                        .collect(Collectors.toMap(AnswerEvaluation::getTurnId, Function.identity()));
        List<InterviewDtos.TurnDto> turnDtos = turns.stream()
                .map(t -> toTurnDto(t, evalsByTurn.containsKey(t.getId()) ? toEvalDto(evalsByTurn.get(t.getId())) : null))
                .toList();
        return new InterviewDtos.SessionDetailDto(
                toSummaryDto(session),
                realtimeProvider.createClientSessionConfig(session.getId(), userId),
                turnDtos
        );
    }

    private AiModels.ResumeContext resolveResumeContext(UUID userId, UUID resumeId) {
        try {
            return toAiContext(resumeService.get(userId, resumeId));
        } catch (ApiException ex) {
            return AiModels.ResumeContext.empty();
        }
    }

    private static AiModels.ResumeContext toAiContext(com.interviewcoach.resume.dto.ResumeDtos.ResumeDetailDto detail) {
        return new AiModels.ResumeContext(
                detail.summary() == null ? "" : detail.summary(),
                detail.experienceYears() == null ? null : detail.experienceYears().doubleValue(),
                detail.skills().stream().map(com.interviewcoach.resume.dto.ResumeDtos.SkillDto::name).toList(),
                detail.projects().stream()
                        .map(p -> new AiModels.ResumeContext.ProjectSnippet(p.title(), p.description(), p.technologies()))
                        .toList()
        );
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

    private static int findCurrentAskedIndex(List<InterviewTurn> turns) {
        for (int i = 0; i < turns.size(); i++) {
            if (turns.get(i).getStatus() == TurnStatus.ASKED) {
                return i;
            }
        }
        return -1;
    }

    private static int countWords(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        return text.trim().split("\\s+").length;
    }

    private static BigDecimal avg(List<Double> values) {
        double mean = values.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        return BigDecimal.valueOf(mean).setScale(2, RoundingMode.HALF_UP);
    }

    public static InterviewDtos.EvaluationDto toEvalDto(AnswerEvaluation e) {
        return new InterviewDtos.EvaluationDto(
                e.getId(), e.getRelevanceScore(), e.getClarityScore(), e.getStructureScore(), e.getLengthScore(),
                e.getResumeConsistencyScore() == null ? null : e.getResumeConsistencyScore().intValue(),
                e.getOverallScore(), e.isDemoScore(), e.getStrengths(), e.getImprovementTips(),
                e.getMissingStarParts(), e.getConsistencyNotes(), e.getBetterAnswer(),
                e.getAiProvider(), e.getAiModel(), e.getLatencyMs(), e.getCreatedAt()
        );
    }

    public static InterviewDtos.SessionSummaryDto toSummaryDto(InterviewSession s) {
        return new InterviewDtos.SessionSummaryDto(
                s.getId(), s.getTitle(), s.getTargetRole(), s.getResumeId(), s.getStatus(),
                s.getTargetQuestionCount(), s.getAnsweredCount(), s.isVoiceEnabled(),
                s.getOverallScore(), s.getAvgRelevance(), s.getAvgClarity(), s.getAvgStructure(),
                s.getAvgLength(), s.getAvgResumeConsistency(), s.getReportStatus(),
                s.getAiProvider(), s.getStartedAt(), s.getCompletedAt(), s.getCreatedAt()
        );
    }

    private static InterviewDtos.TurnDto toTurnDto(InterviewTurn t, InterviewDtos.EvaluationDto eval) {
        return new InterviewDtos.TurnDto(
                t.getId(), t.getSequenceNo(), t.getFollowupDepth(), t.getParentTurnId(),
                t.getQuestionId(), t.isResumeBased(), t.getResumeRefType(), t.getResumeRefLabel(),
                t.getQuestionText(), t.getAnswerText(), t.getInputMode(), t.getTranscriptSource(),
                t.getWordCount(), t.getDurationSeconds(), t.getStatus(), eval, t.getAskedAt(), t.getAnsweredAt()
        );
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
