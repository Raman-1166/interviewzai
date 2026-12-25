package com.interviewcoach.training.dto;

import com.interviewcoach.interview.domain.InputMode;
import com.interviewcoach.interview.dto.InterviewDtos;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class TrainingDtos {

    private TrainingDtos() {
    }

    public record SubmitAttemptRequest(
            UUID questionId,
            UUID sourceTurnId,
            UUID retryOfAttemptId,
            boolean attachActiveResume,
            @NotBlank @Size(min = 1, max = 5000) String answerText,
            @NotNull InputMode inputMode,
            @Min(0) @Max(1800) Integer durationSeconds
    ) {
    }

    public record TrainingAttemptDto(
            UUID id,
            UUID questionId,
            String questionText,
            UUID resumeId,
            UUID sourceTurnId,
            UUID retryOfAttemptId,
            int attemptNumber,
            String answerText,
            InputMode inputMode,
            int wordCount,
            Integer durationSeconds,
            InterviewDtos.EvaluationDto evaluation,
            Instant createdAt
    ) {
    }

    public record ScoreDeltaDto(
            int relevanceDelta,
            int clarityDelta,
            int structureDelta,
            int lengthDelta,
            Integer resumeConsistencyDelta,
            BigDecimal overallDelta,
            boolean improved
    ) {
    }

    public record AttemptComparisonResponse(
            TrainingAttemptDto baseline,
            TrainingAttemptDto current,
            ScoreDeltaDto delta
    ) {
    }

    public record SourceTurnComparisonResponse(
            UUID sourceTurnId,
            String questionText,
            InterviewDtos.EvaluationDto baselineEvaluation,
            TrainingAttemptDto attempt,
            ScoreDeltaDto delta
    ) {
    }
}
