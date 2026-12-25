import { request } from './client';
import type { Category, Question } from './types';
export function listQuestions(category?: string): Promise<Question[]> {
  const query = category ? `?category=${encodeURIComponent(category)}` : '';
  return request<Question[]>('GET', `/questions${query}`);
}

export function listCategories(): Promise<Category[]> {
  return request<Category[]>('GET', '/questions/categories');
}
