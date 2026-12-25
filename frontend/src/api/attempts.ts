import { request } from './client';
import type { Attempt, AttemptSummary, PageResponse } from './types';

export function createAttempt(questionId: number, answer: string): Promise<Attempt> {
  return request<Attempt>('POST', '/attempts', { questionId, answer });
}

export function listAttempts(page: number, size: number): Promise<PageResponse<AttemptSummary>> {
  return request<PageResponse<AttemptSummary>>('GET', `/attempts?page=${page}&size=${size}`);
}

export function getAttempt(id: number): Promise<Attempt> {
  return request<Attempt>('GET', `/attempts/${id}`);
}

export async function deleteAttempt(id: number): Promise<void> {
  await request<void>('DELETE', `/attempts/${id}`);
}
