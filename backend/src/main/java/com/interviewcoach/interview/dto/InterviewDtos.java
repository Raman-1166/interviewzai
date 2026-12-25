package com.interviewcoach.interview.dto;

import com.interviewcoach.interview.domain.InputMode;
import com.interviewcoach.interview.domain.InterviewStatus;
import com.interviewcoach.interview.domain.ReportStatus;
import com.interviewcoach.interview.domain.TranscriptSource;
import com.interviewcoach.interview.domain.TurnStatus;
import com.interviewcoach.voice.RealtimeInterviewProvider;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class InterviewDtos {

    private InterviewDtos() {
    }

    public record CreateInterviewRequest(
            @Size(max = 160) String title,
            @Size(max = 120) String targetRole,
            @Min(10) @Max(12) int questionCount,
            boolean voiceEnabled,
            UUID resumeId
    ) {
    }

    public record InterviewConsentRequest(
            @NotBlank @Size(max = 20) String consentVersion,
            boolean aiEvaluationAccepted,
            boolean voiceRecordingAccepted,
            boolean browserSpeechDisclosureAccepted
    ) {
    }

    public record SubmitAnswerRequest(
            @NotBlank @Size(min = 1, max = 5000) String answerText,
            @NotNull InputMode inputMode,
            @NotNull TranscriptSource transcriptSource,
            @Min(0) @Max(1800) Integer durationSeconds
    ) {
    }

    public record EvaluationDto(
            UUID id,
            int relevanceScore,
            int clarityScore,
            int structureScore,
            int lengthScore,
            Integer resumeConsistencyScore,
            BigDecimal overallScore,
            boolean isDemoScore,
            List<String> strengths,
            List<String> improvementTips,
            List<String> missingStarParts,
            String consistencyNotes,
            String betterAnswer,
            String aiProvider,
            String aiModel,
            Integer latencyMs,
            Instant createdAt
    ) {
    }

    public record TurnDto(
            UUID id,
            int sequenceNo,
            int followupDepth,
            UUID parentTurnId,
            UUID questionId,
            boolean resumeBased,
            String resumeRefType,
            String resumeRefLabel,
            String questionText,
            String answerText,
            InputMode inputMode,
            TranscriptSource transcriptSource,
            Integer wordCount,
            Integer durationSeconds,
            TurnStatus status,
            EvaluationDto evaluation,
            Instant askedAt,
            Instant answeredAt
    ) {
    }

    public record SessionSummaryDto(
            UUID id,
            String title,
            String targetRole,
            UUID resumeId,
            InterviewStatus status,
            int targetQuestionCount,
            int answeredCount,
            boolean voiceEnabled,
            BigDecimal overallScore,
            BigDecimal avgRelevance,
            BigDecimal avgClarity,
            BigDecimal avgStructure,
            BigDecimal avgLength,
            BigDecimal avgResumeConsistency,
            ReportStatus reportStatus,
            String aiProvider,
            Instant startedAt,
            Instant completedAt,
            Instant createdAt
    ) {
    }

    public record SessionDetailDto(
            SessionSummaryDto session,
            RealtimeInterviewProvider.ClientSessionConfig realtimeConfig,
            List<TurnDto> turns
    ) {
    }

    public record AnswerSubmissionResponse(
            TurnDto evaluatedTurn,
            boolean followUpInserted,
            TurnDto nextTurn,
            InterviewStatus sessionStatus,
            ReportStatus reportStatus,
            BigDecimal sessionOverallScore
    ) {
    }

    public record ReportResponse(
            UUID sessionId,
            ReportStatus reportStatus,
            Map<String, Object> report
    ) {
    }
}
