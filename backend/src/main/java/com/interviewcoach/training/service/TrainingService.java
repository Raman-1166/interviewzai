package com.interviewcoach.training.service;

import com.interviewcoach.ai.AiModels;
import com.interviewcoach.ai.AiProvider;
import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.evaluation.domain.AnswerEvaluation;
import com.interviewcoach.evaluation.repository.AnswerEvaluationRepository;
import com.interviewcoach.interview.domain.InterviewTurn;
import com.interviewcoach.interview.repository.InterviewTurnRepository;
import com.interviewcoach.interview.service.InterviewService;
import com.interviewcoach.question.domain.Question;
import com.interviewcoach.question.repository.QuestionRepository;
import com.interviewcoach.resume.service.ResumeService;
import com.interviewcoach.training.domain.PracticeAttempt;
import com.interviewcoach.training.dto.TrainingDtos;
import com.interviewcoach.training.repository.PracticeAttemptRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TrainingService {

    private static final Logger log = LoggerFactory.getLogger(TrainingService.class);
    private static final int MAX_PAGE_SIZE = 50;

    private final PracticeAttemptRepository attemptRepository;
    private final AnswerEvaluationRepository evaluationRepository;
    private final QuestionRepository questionRepository;
    private final InterviewTurnRepository turnRepository;
    private final ResumeService resumeService;
    private final AiProvider aiProvider;
    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final Clock clock;

    public TrainingService(
            PracticeAttemptRepository attemptRepository,
            AnswerEvaluationRepository evaluationRepository,
            QuestionRepository questionRepository,
            InterviewTurnRepository turnRepository,
            ResumeService resumeService,
            AiProvider aiProvider,
            ObjectProvider<StringRedisTemplate> redisProvider,
            Clock clock
    ) {
        this.attemptRepository = attemptRepository;
        this.evaluationRepository = evaluationRepository;
        this.questionRepository = questionRepository;
        this.turnRepository = turnRepository;
        this.resumeService = resumeService;
        this.aiProvider = aiProvider;
        this.redisProvider = redisProvider;
        this.clock = clock;
    }

    @Transactional
    public TrainingDtos.TrainingAttemptDto submitAttempt(UUID userId, TrainingDtos.SubmitAttemptRequest request) {
        Target target = resolveTarget(userId, request);
        UUID resumeId = null;
        AiModels.ResumeContext resumeCtx = null;
        if (request.attachActiveResume()) {
            var activeOpt = resumeService.getActive(userId);
            if (activeOpt.isPresent()) {
                var detail = activeOpt.get();
                resumeId = detail.id();
                resumeCtx = new AiModels.ResumeContext(
                        detail.summary() == null ? "" : detail.summary(),
                        detail.experienceYears() == null ? null : detail.experienceYears().doubleValue(),
                        detail.skills().stream().map(com.interviewcoach.resume.dto.ResumeDtos.SkillDto::name).toList(),
                        detail.projects().stream()
                                .map(p -> new AiModels.ResumeContext.ProjectSnippet(p.title(), p.description(), p.technologies()))
                                .toList()
                );
            }
        }

        String answer = request.answerText().trim();
        int wordCount = answer.isEmpty() ? 0 : answer.split("\\s+").length;
        AiModels.EvaluationResult evalResult = aiProvider.evaluateAnswer(new AiModels.EvaluationRequest(
                target.questionText(),
                target.hint(),
                answer,
                request.durationSeconds(),
                resumeCtx != null,
                resumeCtx
        ));

        Instant now = clock.instant();
        PracticeAttempt attempt = new PracticeAttempt(
                UuidV7.generate(),
                userId,
                target.questionId(),
                target.questionText(),
                resumeId,
                target.sourceTurnId(),
                target.retryOfAttemptId(),
                target.attemptNumber(),
                answer,
                request.inputMode(),
                wordCount,
                request.durationSeconds(),
                now
        );
        attemptRepository.save(attempt);

        AnswerEvaluation evaluation = new AnswerEvaluation(
                UuidV7.generate(),
                userId,
                null,
                attempt.getId(),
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
        evictDashboard(userId);
        return toDto(attempt, evaluation);
    }

    @Transactional(readOnly = true)
    public PageResponse<TrainingDtos.TrainingAttemptDto> listAttempts(UUID userId, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        Page<PracticeAttempt> paged = attemptRepository.findByUserIdOrderByCreatedAtDesc(
                userId, PageRequest.of(safePage, safeSize));
        Map<UUID, AnswerEvaluation> evalMap = loadEvaluations(userId, paged.getContent());
        return PageResponse.from(paged.map(a -> toDto(a, evalMap.get(a.getId()))));
    }

    @Transactional(readOnly = true)
    public TrainingDtos.TrainingAttemptDto getAttempt(UUID userId, UUID attemptId) {
        PracticeAttempt attempt = attemptRepository.findByIdAndUserId(attemptId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Practice attempt not found."));
        AnswerEvaluation eval = evaluationRepository.findByAttemptIdAndUserId(attemptId, userId).orElse(null);
        return toDto(attempt, eval);
    }

    @Transactional(readOnly = true)
    public List<TrainingDtos.TrainingAttemptDto> questionHistory(UUID userId, UUID questionId) {
        List<PracticeAttempt> attempts = attemptRepository
                .findByUserIdAndQuestionIdOrderByAttemptNumberDesc(userId, questionId);
        Map<UUID, AnswerEvaluation> evalMap = loadEvaluations(userId, attempts);
        return attempts.stream().map(a -> toDto(a, evalMap.get(a.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public TrainingDtos.AttemptComparisonResponse compareAttempts(UUID userId, UUID baselineId, UUID currentId) {
        PracticeAttempt baseline = attemptRepository.findByIdAndUserId(baselineId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Baseline attempt not found."));
        PracticeAttempt current = attemptRepository.findByIdAndUserId(currentId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Current attempt not found."));
        AnswerEvaluation baseEval = evaluationRepository.findByAttemptIdAndUserId(baselineId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Baseline evaluation not found."));
        AnswerEvaluation currEval = evaluationRepository.findByAttemptIdAndUserId(currentId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Current evaluation not found."));
        return new TrainingDtos.AttemptComparisonResponse(
                toDto(baseline, baseEval),
                toDto(current, currEval),
                computeDelta(baseEval, currEval)
        );
    }

    @Transactional(readOnly = true)
    public TrainingDtos.SourceTurnComparisonResponse compareWithSourceTurn(UUID userId, UUID attemptId) {
        PracticeAttempt attempt = attemptRepository.findByIdAndUserId(attemptId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Practice attempt not found."));
        if (attempt.getSourceTurnId() == null) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "This practice attempt is not linked to an interview turn.");
        }
        AnswerEvaluation turnEval = evaluationRepository.findByTurnIdAndUserId(attempt.getSourceTurnId(), userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Original interview evaluation not found."));
        AnswerEvaluation attemptEval = evaluationRepository.findByAttemptIdAndUserId(attemptId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Practice attempt evaluation not found."));
        return new TrainingDtos.SourceTurnComparisonResponse(
                attempt.getSourceTurnId(),
                attempt.getQuestionText(),
                InterviewService.toEvalDto(turnEval),
                toDto(attempt, attemptEval),
                computeDelta(turnEval, attemptEval)
        );
    }

    @Transactional
    public void deleteAttempt(UUID userId, UUID attemptId) {
        PracticeAttempt attempt = attemptRepository.findByIdAndUserId(attemptId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Practice attempt not found."));
        // DB ON DELETE CASCADE automatically deletes the linked answer_evaluation and bookmarks.
        attemptRepository.delete(attempt);
        evictDashboard(userId);
    }

    private Target resolveTarget(UUID userId, TrainingDtos.SubmitAttemptRequest request) {
        if (request.retryOfAttemptId() != null) {
            PracticeAttempt prev = attemptRepository.findByIdAndUserId(request.retryOfAttemptId(), userId)
                    .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Previous attempt not found."));
            int nextNumber = prev.getQuestionId() != null
                    ? attemptRepository.findMaxAttemptNumberByQuestion(userId, prev.getQuestionId()) + 1
                    : prev.getSourceTurnId() != null
                            ? attemptRepository.findMaxAttemptNumberBySourceTurn(userId, prev.getSourceTurnId()) + 1
                            : prev.getAttemptNumber() + 1;
            return new Target(prev.getQuestionId(), prev.getQuestionText(), null, prev.getSourceTurnId(), prev.getId(), nextNumber);
        }
        if (request.sourceTurnId() != null) {
            InterviewTurn turn = turnRepository.findByIdAndUserId(request.sourceTurnId(), userId)
                    .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Interview turn not found."));
            int nextNumber = turn.getQuestionId() != null
                    ? attemptRepository.findMaxAttemptNumberByQuestion(userId, turn.getQuestionId()) + 1
                    : attemptRepository.findMaxAttemptNumberBySourceTurn(userId, turn.getId()) + 1;
            return new Target(turn.getQuestionId(), turn.getQuestionText(), null, turn.getId(), null, nextNumber);
        }
        if (request.questionId() != null) {
            Question question = questionRepository.findByIdAndActiveTrue(request.questionId())
                    .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Question not found."));
            int nextNumber = attemptRepository.findMaxAttemptNumberByQuestion(userId, question.getId()) + 1;
            return new Target(question.getId(), question.getQuestionText(), question.getEvaluationHint(), null, null, nextNumber);
        }
        throw new ApiException(ErrorCode.VALIDATION_ERROR, "Provide questionId, sourceTurnId, or retryOfAttemptId.");
    }

    private Map<UUID, AnswerEvaluation> loadEvaluations(UUID userId, List<PracticeAttempt> attempts) {
        if (attempts.isEmpty()) {
            return Map.of();
        }
        List<UUID> ids = attempts.stream().map(PracticeAttempt::getId).toList();
        return evaluationRepository.findByAttemptIdInAndUserId(ids, userId).stream()
                .collect(Collectors.toMap(AnswerEvaluation::getAttemptId, Function.identity()));
    }

    public static TrainingDtos.ScoreDeltaDto computeDelta(AnswerEvaluation baseline, AnswerEvaluation current) {
        Integer consDelta = (baseline.getResumeConsistencyScore() != null && current.getResumeConsistencyScore() != null)
                ? current.getResumeConsistencyScore() - baseline.getResumeConsistencyScore()
                : null;
        BigDecimal overallDelta = current.getOverallScore().subtract(baseline.getOverallScore())
                .setScale(2, RoundingMode.HALF_UP);
        return new TrainingDtos.ScoreDeltaDto(
                current.getRelevanceScore() - baseline.getRelevanceScore(),
                current.getClarityScore() - baseline.getClarityScore(),
                current.getStructureScore() - baseline.getStructureScore(),
                current.getLengthScore() - baseline.getLengthScore(),
                consDelta,
                overallDelta,
                overallDelta.compareTo(BigDecimal.ZERO) > 0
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

    private static TrainingDtos.TrainingAttemptDto toDto(PracticeAttempt a, AnswerEvaluation e) {
        return new TrainingDtos.TrainingAttemptDto(
                a.getId(), a.getQuestionId(), a.getQuestionText(), a.getResumeId(),
                a.getSourceTurnId(), a.getRetryOfAttemptId(), a.getAttemptNumber(),
                a.getAnswerText(), a.getInputMode(), a.getWordCount(), a.getDurationSeconds(),
                e == null ? null : InterviewService.toEvalDto(e), a.getCreatedAt()
        );
    }

    private record Target(
            UUID questionId,
            String questionText,
            String hint,
            UUID sourceTurnId,
            UUID retryOfAttemptId,
            int attemptNumber
    ) {
    }
}
