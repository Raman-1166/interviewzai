package com.interviewcoach.ai;

import java.util.List;
import java.util.UUID;

public final class AiModels {

    private AiModels() {
    }

    public record ExtractedSkill(String name, String category) {
    }

    public record ExtractedProject(
            String title,
            String roleTitle,
            String description,
            List<String> technologies,
            List<String> highlights
    ) {
    }

    public record ResumeProfileDraft(
            String summary,
            Double experienceYears,
            List<ExtractedSkill> skills,
            List<ExtractedProject> projects
    ) {
    }

    public record ResumeContext(
            String summary,
            Double experienceYears,
            List<String> skills,
            List<ProjectSnippet> projects
    ) {
        public static ResumeContext empty() {
            return new ResumeContext("", null, List.of(), List.of());
        }

        public record ProjectSnippet(String title, String description, List<String> technologies) {
        }
    }

    public record BankQuestionPrompt(
            UUID id,
            String category,
            String questionText,
            String evaluationHint
    ) {
    }

    public record GeneratedQuestion(
            UUID questionId,
            boolean resumeBased,
            String resumeRefType,
            String resumeRefLabel,
            String questionText
    ) {
    }

    public record FollowUpRequest(
            String originalQuestion,
            String candidateAnswer,
            ResumeContext resumeContext,
            String targetRole,
            int remainingBudget
    ) {
    }

    public record FollowUpDecision(
            boolean shouldFollowUp,
            String followUpQuestion,
            String focusArea
    ) {
    }

    public record EvaluationRequest(
            String questionText,
            String evaluationHint,
            String answerText,
            Integer durationSeconds,
            boolean hasResume,
            ResumeContext resumeContext
    ) {
    }

    public record EvaluationResult(
            int relevanceScore,
            int clarityScore,
            int structureScore,
            int lengthScore,
            Integer resumeConsistencyScore,
            double overallScore,
            boolean isDemoScore,
            List<String> strengths,
            List<String> improvementTips,
            List<String> missingStarParts,
            String consistencyNotes,
            String betterAnswer,
            String aiProvider,
            String aiModel,
            int latencyMs
    ) {
    }

    public record ReportTurnSummary(
            String questionText,
            int relevanceScore,
            int clarityScore,
            int structureScore,
            int lengthScore,
            Integer resumeConsistencyScore,
            double overallScore
    ) {
    }

    public record SessionReport(
            String executiveSummary,
            List<String> strengths,
            List<String> improvementAreas,
            String consistencyAudit,
            List<String> topDrills,
            boolean isDemoReport,
            String aiProvider,
            String aiModel
    ) {
    }
}
