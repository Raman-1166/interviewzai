export type UserRole = 'USER' | 'ADMIN';
export type QuestionDifficulty = 'EASY' | 'MEDIUM' | 'HARD';
export type ResumeParseStatus = 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED';
export type SkillCategory = 'LANGUAGE' | 'FRAMEWORK' | 'CLOUD' | 'DATA' | 'TOOL' | 'SOFT_SKILL' | 'OTHER';
export type ResumeItemSource = 'EXTRACTED' | 'USER_ADDED';
export type InterviewStatus = 'CREATED' | 'IN_PROGRESS' | 'SCORING' | 'COMPLETED' | 'ABANDONED' | 'FAILED';
export type ReportStatus = 'NONE' | 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED';
export type TurnStatus = 'PENDING' | 'ASKED' | 'ANSWERED' | 'SKIPPED' | 'EVALUATED';
export type InputMode = 'VOICE' | 'TEXT';
export type TranscriptSource = 'WEB_SPEECH' | 'REALTIME_API' | 'TYPED';
export type BookmarkType = 'QUESTION' | 'TURN' | 'ATTEMPT';
export type ConsentType = 'VOICE_RECORDING' | 'BROWSER_SPEECH_DISCLOSURE' | 'AI_EVALUATION' | 'RESUME_PROCESSING';

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
  hasNext: boolean;
  hasPrevious: boolean;
}

export interface UserDto {
  id: string;
  email: string;
  displayName: string;
  role: UserRole;
  emailVerified: boolean;
  createdAt: string;
}

export interface ConsentStatusDto {
  consentType: ConsentType;
  consentVersion: string;
  granted: boolean;
  grantedAt: string;
  revokedAt?: string;
}

export interface QuestionDto {
  id: string;
  category: string;
  difficulty: QuestionDifficulty;
  questionText: string;
  evaluationHint?: string;
  tags: string[];
}

export interface AdminQuestionDto extends QuestionDto {
  active: boolean;
  createdBy?: string;
  createdAt: string;
  updatedAt: string;
}

export interface CategoryCountDto {
  category: string;
  count: number;
}

export interface AuditLogDto {
  id: string;
  actorUserId?: string;
  action: string;
  entityType: string;
  entityId?: string;
  metadata: Record<string, unknown>;
  createdAt: string;
}

export interface AdminMetricsSummaryDto {
  totalQuestions: number;
  activeQuestions: number;
  inactiveQuestions: number;
  totalUsers: number;
  verifiedUsers: number;
  totalSessions: number;
  completedSessions: number;
  totalPracticeAttempts: number;
}

export interface ResumeSummaryDto {
  id: string;
  originalFilename: string;
  contentType: string;
  sizeBytes: number;
  parseStatus: ResumeParseStatus;
  parseError?: string;
  active: boolean;
  version: number;
  parsedAt?: string;
  createdAt: string;
  updatedAt: string;
}

export interface SkillDto {
  id: string;
  name: string;
  category: SkillCategory;
  source: ResumeItemSource;
}

export interface ProjectDto {
  id: string;
  title: string;
  roleTitle?: string;
  description: string;
  technologies: string[];
  highlights: string[];
  source: ResumeItemSource;
  sortOrder: number;
}

export interface ResumeDetailDto extends ResumeSummaryDto {
  summary?: string;
  experienceYears?: number;
  skills: SkillDto[];
  projects: ProjectDto[];
}

export interface UploadAcceptedDto {
  resumeId: string;
  jobId: string;
  parseStatus: ResumeParseStatus;
  originalFilename: string;
}

export interface RealtimeCapabilities {
  serverRealtimeAudio: boolean;
  browserWebSpeech: boolean;
  optionalLocalCameraPreview: boolean;
  storesVideo: boolean;
  requiresBrowserSpeechVendorDisclosure: boolean;
}

export interface RealtimeClientConfig {
  provider: string;
  sessionId: string;
  mode: string;
  capabilities: RealtimeCapabilities;
  cameraStoragePolicy: string;
  browserSpeechDisclosure: string;
}

export interface EvaluationDto {
  id: string;
  relevanceScore: number;
  clarityScore: number;
  structureScore: number;
  lengthScore: number;
  resumeConsistencyScore?: number | null;
  overallScore: number;
  isDemoScore: boolean;
  strengths: string[];
  improvementTips: string[];
  missingStarParts: string[];
  consistencyNotes?: string;
  betterAnswer: string;
  aiProvider: string;
  aiModel?: string;
  latencyMs?: number;
  createdAt: string;
}

export interface TurnDto {
  id: string;
  sequenceNo: number;
  followupDepth: number;
  parentTurnId?: string;
  questionId?: string;
  resumeBased: boolean;
  resumeRefType?: string;
  resumeRefLabel?: string;
  questionText: string;
  answerText?: string;
  inputMode?: InputMode;
  transcriptSource?: TranscriptSource;
  wordCount?: number;
  durationSeconds?: number;
  status: TurnStatus;
  evaluation?: EvaluationDto;
  askedAt?: string;
  answeredAt?: string;
}

export interface SessionSummaryDto {
  id: string;
  title: string;
  targetRole?: string;
  resumeId?: string;
  status: InterviewStatus;
  targetQuestionCount: number;
  answeredCount: number;
  voiceEnabled: boolean;
  overallScore?: number;
  avgRelevance?: number;
  avgClarity?: number;
  avgStructure?: number;
  avgLength?: number;
  avgResumeConsistency?: number;
  reportStatus: ReportStatus;
  aiProvider?: string;
  startedAt?: string;
  completedAt?: string;
  createdAt: string;
}

export interface SessionDetailDto {
  session: SessionSummaryDto;
  realtimeConfig: RealtimeClientConfig;
  turns: TurnDto[];
}

export interface AnswerSubmissionResponse {
  evaluatedTurn: TurnDto;
  followUpInserted: boolean;
  nextTurn?: TurnDto;
  sessionStatus: InterviewStatus;
  reportStatus: ReportStatus;
  sessionOverallScore?: number;
}

export interface ReportResponse {
  sessionId: string;
  reportStatus: ReportStatus;
  report?: {
    executiveSummary: string;
    strengths: string[];
    improvementAreas: string[];
    consistencyAudit: string;
    topDrills: string[];
    isDemoReport: boolean;
    aiProvider: string;
  };
}

export interface TrainingAttemptDto {
  id: string;
  questionId?: string;
  questionText: string;
  resumeId?: string;
  sourceTurnId?: string;
  retryOfAttemptId?: string;
  attemptNumber: number;
  answerText: string;
  inputMode: InputMode;
  wordCount: number;
  durationSeconds?: number;
  evaluation?: EvaluationDto;
  createdAt: string;
}

export interface ScoreDeltaDto {
  relevanceDelta: number;
  clarityDelta: number;
  structureDelta: number;
  lengthDelta: number;
  resumeConsistencyDelta?: number | null;
  overallDelta: number;
  improved: boolean;
}

export interface AttemptComparisonResponse {
  baseline: TrainingAttemptDto;
  current: TrainingAttemptDto;
  delta: ScoreDeltaDto;
}

export interface SourceTurnComparisonResponse {
  sourceTurnId: string;
  questionText: string;
  baselineEvaluation: EvaluationDto;
  attempt: TrainingAttemptDto;
  delta: ScoreDeltaDto;
}

export interface BookmarkDto {
  id: string;
  type: BookmarkType;
  targetId: string;
  title: string;
  subtitle: string;
  overallScore?: number;
  isDemoScore: boolean;
  note?: string;
  createdAt: string;
}

export interface BookmarkKeysDto {
  questions: Record<string, string>;
  turns: Record<string, string>;
  attempts: Record<string, string>;
}

export interface DashboardSummaryDto {
  totalInterviews: number;
  completedInterviews: number;
  totalPracticeAttempts: number;
  totalEvaluations: number;
  bookmarkedCount: number;
  hasActiveResume: boolean;
  activeResumeSkillCount: number;
  activeResumeProjectCount: number;
  activeResumeStatus?: string;
  averages: {
    relevance?: number;
    clarity?: number;
    structure?: number;
    length?: number;
    resumeConsistency?: number;
    overall?: number;
  };
  weakestDimension?: string;
  strongestDimension?: string;
  recentTrend: Array<{
    timestamp: string;
    type: 'INTERVIEW' | 'TRAINING';
    itemId: string;
    label: string;
    overallScore: number;
    isDemoScore: boolean;
  }>;
  categoryScores: Array<{
    category: string;
    count: number;
    avgOverall: number;
  }>;
  containsDemoScores: boolean;
}

export interface HistoryItemDto {
  id: string;
  type: 'INTERVIEW' | 'TRAINING';
  title: string;
  subtitle: string;
  status: string;
  overallScore?: number;
  isDemoScore: boolean;
  createdAt: string;
}
