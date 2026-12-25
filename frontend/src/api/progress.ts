import { request } from './client';
import type { Progress } from './types';

export function getProgress(): Promise<Progress> {
  return request<Progress>('GET', '/progress');
}
