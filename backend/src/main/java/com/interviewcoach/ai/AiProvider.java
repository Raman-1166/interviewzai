package com.interviewcoach.ai;

import java.util.List;

public interface AiProvider {

    AiModels.ResumeProfileDraft extractResumeProfile(String rawText);

    List<AiModels.GeneratedQuestion> generateInterviewQuestions(
            AiModels.ResumeContext resume,
            List<AiModels.BankQuestionPrompt> bank,
            String targetRole,
            int count
    );

    AiModels.FollowUpDecision generateFollowUp(AiModels.FollowUpRequest request);

    AiModels.EvaluationResult evaluateAnswer(AiModels.EvaluationRequest request);

    AiModels.SessionReport generateSessionReport(
            String targetRole,
            List<AiModels.ReportTurnSummary> turns,
            AiModels.ResumeContext resume
    );

    String providerName();

    boolean isDemoProvider();
}
