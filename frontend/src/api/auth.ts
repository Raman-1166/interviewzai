import { request } from './client';
import type { User } from './types';

export function login(email: string, password: string): Promise<User> {
  return request<User>('POST', '/auth/login', { email, password });
}

export function register(email: string, password: string, displayName: string): Promise<User> {
  return request<User>('POST', '/auth/register', { email, password, displayName });
}

export async function logout(): Promise<void> {
  await request<void>('POST', '/auth/logout');
}

export function me(): Promise<User> {
  return request<User>('GET', '/auth/me');
}
