package com.hrroundtrainer.web;

import com.hrroundtrainer.dto.request.CreateAttemptRequest;
import com.hrroundtrainer.dto.response.AttemptResponse;
import com.hrroundtrainer.dto.response.AttemptSummaryResponse;
import com.hrroundtrainer.dto.response.PageResponse;
import com.hrroundtrainer.exception.ErrorResponse;
import com.hrroundtrainer.security.UserPrincipal;
import com.hrroundtrainer.service.AttemptService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/attempts")
@Validated
@Tag(name = "Attempts", description = "Submit answers, read feedback, view and delete your history.")
@SecurityRequirement(name = "jwtCookie")
public class AttemptController {

    private final AttemptService attemptService;

    public AttemptController(AttemptService attemptService) {
        this.attemptService = attemptService;
    }

    @PostMapping
    @Operation(summary = "Submit an answer and get AI feedback",
            description = "Scores clarity, structure and length from 1 to 10. The attempt is saved only when the "
                    + "AI service returns a valid result. A provider failure returns 502 and saves nothing.")
    @ApiResponse(responseCode = "201", description = "Attempt saved with feedback")
    @ApiResponse(responseCode = "400", description = "Invalid input",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "401", description = "Not authenticated")
    @ApiResponse(responseCode = "404", description = "Question does not exist",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "429", description = "Too many attempts, try again later",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "502", description = "AI provider failed or returned an invalid result",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<AttemptResponse> create(@AuthenticationPrincipal UserPrincipal principal,
                                                  @Valid @RequestBody CreateAttemptRequest request) {
        AttemptResponse response = attemptService.create(principal.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    @Operation(summary = "List your attempts", description = "Newest first. Page starts at 0. Size is 1 to 50.")
    @ApiResponse(responseCode = "200", description = "One page of attempt summaries")
    @ApiResponse(responseCode = "400", description = "Invalid page or size",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "401", description = "Not authenticated")
    public PageResponse<AttemptSummaryResponse> list(
            @AuthenticationPrincipal UserPrincipal principal,
            @Parameter(description = "Page number, starting at 0", example = "0")
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "Page must be 0 or more.")
            int page,
            @Parameter(description = "Page size, 1 to 50", example = "10")
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "Size must be at least 1.")
            @Max(value = 50, message = "Size must be at most 50.")
            int size) {
        return attemptService.list(principal.id(), page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one attempt with feedback")
    @ApiResponse(responseCode = "200", description = "Attempt with scores, suggestions and better answer")
    @ApiResponse(responseCode = "400", description = "Id is not a number",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "401", description = "Not authenticated")
    @ApiResponse(responseCode = "404", description = "Attempt does not exist or belongs to another user")
    public AttemptResponse get(@AuthenticationPrincipal UserPrincipal principal,
                               @PathVariable long id) {
        return attemptService.get(principal.id(), id);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete one of your attempts")
    @ApiResponse(responseCode = "204", description = "Attempt deleted")
    @ApiResponse(responseCode = "400", description = "Id is not a number",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "401", description = "Not authenticated")
    @ApiResponse(responseCode = "404", description = "Attempt does not exist or belongs to another user")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal UserPrincipal principal,
                                       @PathVariable long id) {
        attemptService.delete(principal.id(), id);
        return ResponseEntity.noContent().build();
    }
}
