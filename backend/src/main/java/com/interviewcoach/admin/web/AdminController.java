package com.interviewcoach.admin.web;

import com.interviewcoach.admin.service.AdminQuestionService;
import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.question.domain.QuestionDifficulty;
import com.interviewcoach.question.dto.QuestionDtos;
import com.interviewcoach.security.UserPrincipal;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminQuestionService adminQuestionService;

    public AdminController(AdminQuestionService adminQuestionService) {
        this.adminQuestionService = adminQuestionService;
    }

    @GetMapping("/questions")
    public ResponseEntity<PageResponse<QuestionDtos.AdminQuestionDto>> listQuestions(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) QuestionDifficulty difficulty,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(adminQuestionService.listAll(q, category, difficulty, active, page, size));
    }

    @PostMapping("/questions")
    public ResponseEntity<QuestionDtos.AdminQuestionDto> createQuestion(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody QuestionDtos.UpsertQuestionRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(adminQuestionService.create(principal.id(), request));
    }

    @PutMapping("/questions/{id}")
    public ResponseEntity<QuestionDtos.AdminQuestionDto> updateQuestion(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody QuestionDtos.UpsertQuestionRequest request
    ) {
        return ResponseEntity.ok(adminQuestionService.update(principal.id(), id, request));
    }

    @PatchMapping("/questions/{id}/status")
    public ResponseEntity<QuestionDtos.AdminQuestionDto> updateStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody QuestionDtos.UpdateQuestionStatusRequest request
    ) {
        return ResponseEntity.ok(adminQuestionService.setStatus(principal.id(), id, request.active()));
    }

    @DeleteMapping("/questions/{id}")
    public ResponseEntity<Void> deleteQuestion(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        adminQuestionService.delete(principal.id(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<PageResponse<QuestionDtos.AuditLogDto>> auditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(adminQuestionService.listAuditLogs(page, size));
    }

    @GetMapping("/metrics/summary")
    public ResponseEntity<QuestionDtos.AdminMetricsSummaryDto> metricsSummary() {
        return ResponseEntity.ok(adminQuestionService.getMetricsSummary());
    }
}
