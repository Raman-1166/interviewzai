import { request } from './client';
import type {
  AdminMetricsSummaryDto,
  AdminQuestionDto,
  AnswerSubmissionResponse,
  AttemptComparisonResponse,
  AuditLogDto,
  BookmarkDto,
  BookmarkKeysDto,
  BookmarkType,
  CategoryCountDto,
  ConsentStatusDto,
  ConsentType,
  DashboardSummaryDto,
  HistoryItemDto,
  InputMode,
  InterviewStatus,
  PageResponse,
  ProjectDto,
  QuestionDifficulty,
  QuestionDto,
  ReportResponse,
  ResumeDetailDto,
  ResumeSummaryDto,
  SessionDetailDto,
  SessionSummaryDto,
  SkillCategory,
  SkillDto,
  SourceTurnComparisonResponse,
  TrainingAttemptDto,
  TranscriptSource,
  UploadAcceptedDto,
  UserDto,
} from './types';

function qs(params: Record<string, string | number | boolean | undefined | null>): string {
  const sp = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== null && v !== '') {
      sp.set(k, String(v));
    }
  }
  const s = sp.toString();
  return s ? `?${s}` : '';
}

export const api = {
  auth: {
    me: () => request<UserDto>('GET', '/auth/me'),
    register: (body: { email: string; password: string; displayName: string }) =>
      request<UserDto>('POST', '/auth/register', { body, skipRefresh: true }),
    login: (body: { email: string; password: string }) =>
      request<UserDto>('POST', '/auth/login', { body, skipRefresh: true }),
    logout: () => request<void>('POST', '/auth/logout', { skipRefresh: true }),
    verifyEmail: (token: string) =>
      request<void>('POST', '/auth/verify-email', { body: { token }, skipRefresh: true }),
    resendVerification: () => request<void>('POST', '/auth/resend-verification'),
    forgotPassword: (email: string) =>
      request<void>('POST', '/auth/forgot-password', { body: { email }, skipRefresh: true }),
    resetPassword: (token: string, newPassword: string) =>
      request<void>('POST', '/auth/reset-password', { body: { token, newPassword }, skipRefresh: true }),
  },
  account: {
    consents: () => request<ConsentStatusDto[]>('GET', '/account/consents'),
    updateConsents: (consents: Array<{ consentType: ConsentType; consentVersion: string; granted: boolean }>) =>
      request<ConsentStatusDto[]>('POST', '/account/consents', { body: { consents } }),
    deleteAccount: (password: string, confirmationText: string) =>
      request<void>('DELETE', '/account', { body: { password, confirmationText } }),
  },
  questions: {
    list: (p: { q?: string; category?: string; difficulty?: QuestionDifficulty | ''; page?: number; size?: number }) =>
      request<PageResponse<QuestionDto>>('GET', `/questions${qs(p)}`),
    categories: () => request<CategoryCountDto[]>('GET', '/questions/categories'),
    get: (id: string) => request<QuestionDto>('GET', `/questions/${id}`),
  },
  resumes: {
    upload: (file: File) => {
      const formData = new FormData();
      formData.append('file', file);
      return request<UploadAcceptedDto>('POST', '/resumes', { formData });
    },
    list: () => request<ResumeSummaryDto[]>('GET', '/resumes'),
    active: () => request<ResumeDetailDto>('GET', '/resumes/active'),
    get: (id: string) => request<ResumeDetailDto>('GET', `/resumes/${id}`),
    updateProfile: (id: string, body: { summary?: string; experienceYears?: number }) =>
      request<ResumeDetailDto>('PUT', `/resumes/${id}/profile`, { body }),
    addSkill: (id: string, body: { name: string; category: SkillCategory }) =>
      request<SkillDto>('POST', `/resumes/${id}/skills`, { body }),
    deleteSkill: (id: string, skillId: string) =>
      request<void>('DELETE', `/resumes/${id}/skills/${skillId}`),
    addProject: (
      id: string,
      body: { title: string; roleTitle?: string; description: string; technologies: string[]; highlights: string[] },
    ) => request<ProjectDto>('POST', `/resumes/${id}/projects`, { body }),
    updateProject: (
      id: string,
      projectId: string,
      body: { title: string; roleTitle?: string; description: string; technologies: string[]; highlights: string[] },
    ) => request<ProjectDto>('PUT', `/resumes/${id}/projects/${projectId}`, { body }),
    deleteProject: (id: string, projectId: string) =>
      request<void>('DELETE', `/resumes/${id}/projects/${projectId}`),
    activate: (id: string) => request<ResumeDetailDto>('POST', `/resumes/${id}/activate`),
    remove: (id: string) => request<void>('DELETE', `/resumes/${id}`),
  },
  interviews: {
    create: (body: { title?: string; targetRole?: string; questionCount: number; voiceEnabled: boolean; resumeId?: string }) =>
      request<SessionDetailDto>('POST', '/interviews', { body }),
    consent: (
      id: string,
      body: {
        consentVersion: string;
        aiEvaluationAccepted: boolean;
        voiceRecordingAccepted: boolean;
        browserSpeechDisclosureAccepted: boolean;
      },
    ) => request<SessionDetailDto>('POST', `/interviews/${id}/consent`, { body }),
    list: (p: { q?: string; status?: InterviewStatus | ''; page?: number; size?: number }) =>
      request<PageResponse<SessionSummaryDto>>('GET', `/interviews${qs(p)}`),
    get: (id: string) => request<SessionDetailDto>('GET', `/interviews/${id}`),
    submitAnswer: (
      id: string,
      body: { answerText: string; inputMode: InputMode; transcriptSource: TranscriptSource; durationSeconds?: number },
      idempotencyKey: string,
    ) => request<AnswerSubmissionResponse>('POST', `/interviews/${id}/answers`, { body, idempotencyKey }),
    skip: (id: string) => request<AnswerSubmissionResponse>('POST', `/interviews/${id}/skip`),
    abandon: (id: string) => request<SessionSummaryDto>('POST', `/interviews/${id}/abandon`),
    report: (id: string) => request<ReportResponse>('GET', `/interviews/${id}/report`),
    remove: (id: string) => request<void>('DELETE', `/interviews/${id}`),
  },
  training: {
    submit: (
      body: {
        questionId?: string;
        sourceTurnId?: string;
        retryOfAttemptId?: string;
        attachActiveResume: boolean;
        answerText: string;
        inputMode: InputMode;
        durationSeconds?: number;
      },
      idempotencyKey: string,
    ) => request<TrainingAttemptDto>('POST', '/training/attempts', { body, idempotencyKey }),
    list: (p: { page?: number; size?: number }) =>
      request<PageResponse<TrainingAttemptDto>>('GET', `/training/attempts${qs(p)}`),
    get: (id: string) => request<TrainingAttemptDto>('GET', `/training/attempts/${id}`),
    questionHistory: (questionId: string) =>
      request<TrainingAttemptDto[]>('GET', `/training/questions/${questionId}/history`),
    compare: (baselineId: string, currentId: string) =>
      request<AttemptComparisonResponse>('GET', `/training/attempts/${baselineId}/compare/${currentId}`),
    compareSourceTurn: (attemptId: string) =>
      request<SourceTurnComparisonResponse>('GET', `/training/attempts/${attemptId}/compare-source-turn`),
    remove: (id: string) => request<void>('DELETE', `/training/attempts/${id}`),
  },
  dashboard: {
    summary: () => request<DashboardSummaryDto>('GET', '/dashboard/summary'),
  },
  history: {
    search: (p: { q?: string; type?: '' | 'INTERVIEW' | 'TRAINING'; minScore?: string; page?: number; size?: number }) =>
      request<PageResponse<HistoryItemDto>>('GET', `/history${qs(p)}`),
  },
  bookmarks: {
    list: (p: { type?: BookmarkType | ''; page?: number; size?: number }) =>
      request<PageResponse<BookmarkDto>>('GET', `/bookmarks${qs(p)}`),
    keys: () => request<BookmarkKeysDto>('GET', '/bookmarks/keys'),
    create: (body: { questionId?: string; turnId?: string; attemptId?: string; note?: string }) =>
      request<BookmarkDto>('POST', '/bookmarks', { body }),
    remove: (id: string) => request<void>('DELETE', `/bookmarks/${id}`),
  },
  admin: {
    listQuestions: (p: { q?: string; category?: string; difficulty?: QuestionDifficulty | ''; active?: string; page?: number; size?: number }) =>
      request<PageResponse<AdminQuestionDto>>('GET', `/admin/questions${qs(p)}`),
    createQuestion: (body: { category: string; difficulty: QuestionDifficulty; questionText: string; evaluationHint?: string; tags: string[] }) =>
      request<AdminQuestionDto>('POST', '/admin/questions', { body }),
    updateQuestion: (
      id: string,
      body: { category: string; difficulty: QuestionDifficulty; questionText: string; evaluationHint?: string; tags: string[] },
    ) => request<AdminQuestionDto>('PUT', `/admin/questions/${id}`, { body }),
    setStatus: (id: string, active: boolean) =>
      request<AdminQuestionDto>('PATCH', `/admin/questions/${id}/status`, { body: { active } }),
    deleteQuestion: (id: string) => request<void>('DELETE', `/admin/questions/${id}`),
    auditLogs: (p: { page?: number; size?: number }) =>
      request<PageResponse<AuditLogDto>>('GET', `/admin/audit-logs${qs(p)}`),
    metrics: () => request<AdminMetricsSummaryDto>('GET', '/admin/metrics/summary'),
  },
};
