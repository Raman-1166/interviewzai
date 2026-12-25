export interface User {
  id: number;
  email: string;
  displayName: string;
}

export interface Question {
  id: number;
  category: string;
  questionText: string;
}

export interface Category {
  name: string;
  count: number;
}

export interface Attempt {
  id: number;
  questionId: number;
  questionText: string;
  category: string;
  answerText: string;
  clarityScore: number;
  structureScore: number;
  lengthScore: number;
  averageScore: number;
  suggestions: string[];
  betterAnswer: string;
  provider: string;
  createdAt: string;
}

export interface AttemptSummary {
  id: number;
  questionId: number;
  questionText: string;
  category: string;
  clarityScore: number;
  structureScore: number;
  lengthScore: number;
  averageScore: number;
  createdAt: string;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface AverageScores {
  clarity: number;
  structure: number;
  length: number;
  overall: number;
}

export interface CategoryProgress {
  category: string;
  attempts: number;
  clarity: number;
  structure: number;
  length: number;
  overall: number;
}

export interface TrendPoint {
  attemptId: number;
  createdAt: string;
  overallScore: number;
}

export interface Progress {
  totalAttempts: number;
  averageScores: AverageScores;
  byCategory: CategoryProgress[];
  recentTrend: TrendPoint[];
}
