package com.interviewcoach.training.web;

import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.idempotency.IdempotencyScope;
import com.interviewcoach.idempotency.IdempotencyService;
import com.interviewcoach.security.UserPrincipal;
import com.interviewcoach.training.dto.TrainingDtos;
import com.interviewcoach.training.service.TrainingService;
import jakarta.validation.Valid;
import java.util.List;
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
@RequestMapping("/api/v1/training")
public class TrainingController {

    private final TrainingService trainingService;
    private final IdempotencyService idempotencyService;

    public TrainingController(TrainingService trainingService, IdempotencyService idempotencyService) {
        this.trainingService = trainingService;
        this.idempotencyService = idempotencyService;
    }

    @PostMapping("/attempts")
    public ResponseEntity<TrainingDtos.TrainingAttemptDto> submitAttempt(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestHeader(value = IdempotencyService.HEADER_NAME, required = false) String idempotencyKey,
            @Valid @RequestBody TrainingDtos.SubmitAttemptRequest request
    ) {
        return idempotencyService.execute(
                principal.id(),
                IdempotencyScope.TRAINING_ATTEMPT,
                idempotencyKey,
                request,
                HttpStatus.CREATED.value(),
                TrainingDtos.TrainingAttemptDto.class,
                () -> trainingService.submitAttempt(principal.id(), request)
        );
    }

    @GetMapping("/attempts")
    public ResponseEntity<PageResponse<TrainingDtos.TrainingAttemptDto>> listAttempts(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(trainingService.listAttempts(principal.id(), page, size));
    }

    @GetMapping("/attempts/{id}")
    public ResponseEntity<TrainingDtos.TrainingAttemptDto> getAttempt(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(trainingService.getAttempt(principal.id(), id));
    }

    @GetMapping("/questions/{questionId}/history")
    public ResponseEntity<List<TrainingDtos.TrainingAttemptDto>> questionHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID questionId
    ) {
        return ResponseEntity.ok(trainingService.questionHistory(principal.id(), questionId));
    }

    @GetMapping("/attempts/{baselineId}/compare/{currentId}")
    public ResponseEntity<TrainingDtos.AttemptComparisonResponse> compareAttempts(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID baselineId,
            @PathVariable UUID currentId
    ) {
        return ResponseEntity.ok(trainingService.compareAttempts(principal.id(), baselineId, currentId));
    }

    @GetMapping("/attempts/{id}/compare-source-turn")
    public ResponseEntity<TrainingDtos.SourceTurnComparisonResponse> compareSourceTurn(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(trainingService.compareWithSourceTurn(principal.id(), id));
    }

    @DeleteMapping("/attempts/{id}")
    public ResponseEntity<Void> deleteAttempt(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        trainingService.deleteAttempt(principal.id(), id);
        return ResponseEntity.noContent().build();
    }
}
