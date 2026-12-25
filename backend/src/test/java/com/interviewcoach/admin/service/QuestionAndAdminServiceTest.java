package com.interviewcoach.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;

class QuestionAndAdminServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    private QuestionRepository questionRepo;
    private AdminAuditLogRepository auditRepo;
    private QuestionCacheService cacheService;
    private QuestionService questionService;
    private AdminQuestionService adminService;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        questionRepo = mock(QuestionRepository.class);
        auditRepo = mock(AdminAuditLogRepository.class);
        cacheService = mock(QuestionCacheService.class);
        ObjectProvider<JdbcTemplate> jdbcProvider = mock(ObjectProvider.class);

        when(cacheService.getOrLoadPage(anyString(), any(Supplier.class)))
                .thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
        when(cacheService.getOrLoadCategories(any(Supplier.class)))
                .thenAnswer(inv -> ((Supplier<?>) inv.getArgument(0)).get());

        questionService = new QuestionService(questionRepo, cacheService);
        adminService = new AdminQuestionService(questionRepo, auditRepo, cacheService, jdbcProvider, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @SuppressWarnings("unchecked")
    @Test
    void clampsPageSizeTo50AndReturnsActiveQuestions() {
        Question q = new Question(UuidV7.generate(), "Introduction", QuestionDifficulty.EASY,
                "Tell me about yourself.", "Present-past-future", List.of("intro"), null, NOW);
        when(questionRepo.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(inv -> {
                    Pageable p = inv.getArgument(1);
                    assertThat(p.getPageSize()).isEqualTo(50);
                    assertThat(p.getPageNumber()).isZero();
                    return new PageImpl<>(List.of(q), p, 1);
                });

        PageResponse<QuestionDtos.QuestionDto> res = questionService.listActiveQuestions("tell", "intro", QuestionDifficulty.EASY, -3, 999);
        assertThat(res.items()).hasSize(1);
        assertThat(res.size()).isEqualTo(50);
    }

    @Test
    void adminCrudNormalizesTagsWritesAuditLogsAndInvalidatesCache() {
        UUID adminId = UuidV7.generate();
        QuestionDtos.UpsertQuestionRequest createReq = new QuestionDtos.UpsertQuestionRequest(
                "  Leadership  ",
                QuestionDifficulty.HARD,
                "  How do you resolve conflicting roadmap goals?  ",
                "  Use impact vs effort  ",
                List.of("  Leadership ", "ROADMAP", "leadership")
        );

        when(questionRepo.existsByQuestionTextIgnoreCase(anyString())).thenReturn(false);
        QuestionDtos.AdminQuestionDto created = adminService.create(adminId, createReq);

        assertThat(created.category()).isEqualTo("Leadership");
        assertThat(created.tags()).containsExactly("leadership", "roadmap");
        assertThat(created.active()).isTrue();

        // Duplicate rejected
        when(questionRepo.existsByQuestionTextIgnoreCase(createReq.questionText().trim())).thenReturn(true);
        assertThatThrownBy(() -> adminService.create(adminId, createReq))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.CONFLICT);

        // Status toggle & delete
        Question entity = new Question(created.id(), "Leadership", QuestionDifficulty.HARD,
                createReq.questionText().trim(), null, List.of("leadership"), adminId, NOW);
        when(questionRepo.findById(created.id())).thenReturn(Optional.of(entity));

        QuestionDtos.AdminQuestionDto archived = adminService.setStatus(adminId, created.id(), false);
        assertThat(archived.active()).isFalse();

        adminService.delete(adminId, created.id());
        verify(questionRepo).delete(entity);
        verify(auditRepo, times(3)).save(any(AdminAuditLog.class));
        verify(cacheService, times(3)).invalidateAll();
    }
}
