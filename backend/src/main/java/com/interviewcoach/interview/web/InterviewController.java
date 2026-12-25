package com.interviewcoach.interview.web;

import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.idempotency.IdempotencyScope;
import com.interviewcoach.idempotency.IdempotencyService;
import com.interviewcoach.interview.domain.InterviewStatus;
import com.interviewcoach.interview.dto.InterviewDtos;
import com.interviewcoach.interview.service.InterviewService;
import com.interviewcoach.security.UserPrincipal;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/interviews")
public class InterviewController {

    private final InterviewService interviewService;
    private final IdempotencyService idempotencyService;

    public InterviewController(InterviewService interviewService, IdempotencyService idempotencyService) {
        this.interviewService = interviewService;
        this.idempotencyService = idempotencyService;
    }

    @PostMapping
    public ResponseEntity<InterviewDtos.SessionDetailDto> create(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody InterviewDtos.CreateInterviewRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(interviewService.create(principal, request));
    }

    @PostMapping("/{id}/consent")
    public ResponseEntity<InterviewDtos.SessionDetailDto> consent(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody InterviewDtos.InterviewConsentRequest request
    ) {
        return ResponseEntity.ok(interviewService.recordConsent(principal.id(), id, request));
    }

    @GetMapping
    public ResponseEntity<PageResponse<InterviewDtos.SessionSummaryDto>> list(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) InterviewStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(interviewService.list(principal.id(), q, status, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<InterviewDtos.SessionDetailDto> get(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(interviewService.get(principal.id(), id));
    }

    @PostMapping("/{id}/answers")
    public ResponseEntity<InterviewDtos.AnswerSubmissionResponse> submitAnswer(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @RequestHeader(value = IdempotencyService.HEADER_NAME, required = false) String idempotencyKey,
            @Valid @RequestBody InterviewDtos.SubmitAnswerRequest request
    ) {
        return idempotencyService.execute(
                principal.id(),
                IdempotencyScope.INTERVIEW_ANSWER,
                idempotencyKey,
                Map.of("sessionId", id.toString(), "request", request),
                HttpStatus.OK.value(),
                InterviewDtos.AnswerSubmissionResponse.class,
                () -> interviewService.submitAnswer(principal.id(), id, request)
        );
    }

    @PostMapping("/{id}/skip")
    public ResponseEntity<InterviewDtos.AnswerSubmissionResponse> skip(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(interviewService.skipCurrent(principal.id(), id));
    }

    @PostMapping("/{id}/abandon")
    public ResponseEntity<InterviewDtos.SessionSummaryDto> abandon(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(interviewService.abandon(principal.id(), id));
    }

    @GetMapping("/{id}/report")
    public ResponseEntity<InterviewDtos.ReportResponse> report(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(interviewService.getReport(principal.id(), id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        interviewService.delete(principal.id(), id);
        return ResponseEntity.noContent().build();
    }
}
