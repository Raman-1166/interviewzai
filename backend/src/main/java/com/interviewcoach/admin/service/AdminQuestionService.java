package com.interviewcoach.admin.service;

import com.interviewcoach.admin.domain.AdminAuditLog;
import com.interviewcoach.admin.repository.AdminAuditLogRepository;
import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.question.domain.Question;
import com.interviewcoach.question.domain.QuestionDifficulty;
import com.interviewcoach.question.dto.QuestionDtos;
import com.interviewcoach.question.repository.QuestionRepository;
import com.interviewcoach.question.service.QuestionCacheService;
import com.interviewcoach.question.service.QuestionService;
import com.interviewcoach.question.service.QuestionSpecifications;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminQuestionService {

    private final QuestionRepository questionRepository;
    private final AdminAuditLogRepository auditLogRepository;
    private final QuestionCacheService cacheService;
    private final ObjectProvider<JdbcTemplate> jdbcProvider;
    private final Clock clock;

    public AdminQuestionService(
            QuestionRepository questionRepository,
            AdminAuditLogRepository auditLogRepository,
            QuestionCacheService cacheService,
            ObjectProvider<JdbcTemplate> jdbcProvider,
            Clock clock
    ) {
        this.questionRepository = questionRepository;
        this.auditLogRepository = auditLogRepository;
        this.cacheService = cacheService;
        this.jdbcProvider = jdbcProvider;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<QuestionDtos.AdminQuestionDto> listAll(
            String query,
            String category,
            QuestionDifficulty difficulty,
            Boolean active,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, QuestionService.MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(
                safePage,
                safeSize,
                Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.asc("id"))
        );
        Page<Question> result = questionRepository.findAll(
                QuestionSpecifications.filter(query, category, difficulty, active),
                pageable
        );
        return PageResponse.from(result.map(AdminQuestionService::toAdminDto));
    }

    @Transactional
    public QuestionDtos.AdminQuestionDto create(UUID actorId, QuestionDtos.UpsertQuestionRequest request) {
        String text = request.questionText().trim();
        if (questionRepository.existsByQuestionTextIgnoreCase(text)) {
            throw new ApiException(ErrorCode.CONFLICT, "A question with the same text already exists.");
        }
        Instant now = clock.instant();
        Question question = new Question(
                UuidV7.generate(),
                request.category().trim(),
                request.difficulty(),
                text,
                trimToNull(request.evaluationHint()),
                normalizeTags(request.tags()),
                actorId,
                now
        );
        questionRepository.save(question);
        audit(actorId, "QUESTION_CREATED", question.getId(), metadataFor(question), now);
        cacheService.invalidateAll();
        return toAdminDto(question);
    }

    @Transactional
    public QuestionDtos.AdminQuestionDto update(UUID actorId, UUID id, QuestionDtos.UpsertQuestionRequest request) {
        Question question = questionRepository.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Question not found."));
        String text = request.questionText().trim();
        if (questionRepository.existsByQuestionTextIgnoreCaseAndIdNot(text, id)) {
            throw new ApiException(ErrorCode.CONFLICT, "Another question with the same text already exists.");
        }
        Instant now = clock.instant();
        question.update(
                request.category().trim(),
                request.difficulty(),
                text,
                trimToNull(request.evaluationHint()),
                normalizeTags(request.tags()),
                now
        );
        questionRepository.save(question);
        audit(actorId, "QUESTION_UPDATED", question.getId(), metadataFor(question), now);
        cacheService.invalidateAll();
        return toAdminDto(question);
    }

    @Transactional
    public QuestionDtos.AdminQuestionDto setStatus(UUID actorId, UUID id, boolean active) {
        Question question = questionRepository.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Question not found."));
        Instant now = clock.instant();
        question.setActive(active, now);
        questionRepository.save(question);
        audit(actorId, active ? "QUESTION_ACTIVATED" : "QUESTION_ARCHIVED",
                question.getId(), metadataFor(question), now);
        cacheService.invalidateAll();
        return toAdminDto(question);
    }

    @Transactional
    public void delete(UUID actorId, UUID id) {
        Question question = questionRepository.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Question not found."));
        Map<String, Object> meta = metadataFor(question);
        questionRepository.delete(question);
        audit(actorId, "QUESTION_DELETED", id, meta, clock.instant());
        cacheService.invalidateAll();
    }

    @Transactional(readOnly = true)
    public PageResponse<QuestionDtos.AuditLogDto> listAuditLogs(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, QuestionService.MAX_PAGE_SIZE);
        Page<AdminAuditLog> logs = auditLogRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(safePage, safeSize));
        return PageResponse.from(logs.map(l -> new QuestionDtos.AuditLogDto(
                l.getId(), l.getActorUserId(), l.getAction(), l.getEntityType(),
                l.getEntityId(), l.getMetadata(), l.getCreatedAt()
        )));
    }

    @Transactional(readOnly = true)
    public QuestionDtos.AdminMetricsSummaryDto getMetricsSummary() {
        JdbcTemplate jdbc = jdbcProvider.getIfAvailable();
        if (jdbc == null) {
            throw new IllegalStateException("JdbcTemplate unavailable for admin metrics summary");
        }
        return jdbc.queryForObject("""
                SELECT
                    (SELECT COUNT(*) FROM questions) AS total_questions,
                    (SELECT COUNT(*) FROM questions WHERE is_active = TRUE) AS active_questions,
                    (SELECT COUNT(*) FROM questions WHERE is_active = FALSE) AS inactive_questions,
                    (SELECT COUNT(*) FROM users) AS total_users,
                    (SELECT COUNT(*) FROM users WHERE email_verified = TRUE) AS verified_users,
                    (SELECT COUNT(*) FROM interview_sessions) AS total_sessions,
                    (SELECT COUNT(*) FROM interview_sessions WHERE status = 'COMPLETED') AS completed_sessions,
                    (SELECT COUNT(*) FROM practice_attempts) AS total_attempts
                """, (rs, rowNum) -> new QuestionDtos.AdminMetricsSummaryDto(
                rs.getLong("total_questions"),
                rs.getLong("active_questions"),
                rs.getLong("inactive_questions"),
                rs.getLong("total_users"),
                rs.getLong("verified_users"),
                rs.getLong("total_sessions"),
                rs.getLong("completed_sessions"),
                rs.getLong("total_attempts")
        ));
    }

    private void audit(UUID actorId, String action, UUID entityId, Map<String, Object> metadata, Instant now) {
        auditLogRepository.save(new AdminAuditLog(
                UuidV7.generate(), actorId, action, "QUESTION", entityId, metadata, now));
    }

    private static Map<String, Object> metadataFor(Question q) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("category", q.getCategory());
        meta.put("difficulty", q.getDifficulty().name());
        meta.put("active", q.isActive());
        return meta;
    }

    private static List<String> normalizeTags(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return List.of();
        }
        return tags.stream()
                .map(t -> t.trim().toLowerCase(Locale.ROOT))
                .filter(t -> !t.isEmpty())
                .distinct()
                .toList();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static QuestionDtos.AdminQuestionDto toAdminDto(Question q) {
        return new QuestionDtos.AdminQuestionDto(
                q.getId(),
                q.getCategory(),
                q.getDifficulty(),
                q.getQuestionText(),
                q.getEvaluationHint(),
                q.getTags(),
                q.isActive(),
                q.getCreatedBy(),
                q.getCreatedAt(),
                q.getUpdatedAt()
        );
    }
}
