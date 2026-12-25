export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: Record<string, string>;

  constructor(status: number, code: string, message: string, fieldErrors: Record<string, string> = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
  }
}

type Method = 'GET' | 'POST' | 'DELETE';

function readCookie(name: string): string | null {
  const prefix = `${name}=`;
  for (const part of document.cookie.split(';')) {
    const item = part.trim();
    if (item.startsWith(prefix)) {
      return decodeURIComponent(item.slice(prefix.length));
    }
  }
  return null;
}

async function send(method: Method, path: string, body?: unknown): Promise<Response> {
  const headers: Record<string, string> = { Accept: 'application/json' };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (method !== 'GET') {
    // Spring Security checks this header against the XSRF-TOKEN cookie.
    const token = readCookie('XSRF-TOKEN');
    if (token) {
      headers['X-XSRF-TOKEN'] = token;
    }
  }
  try {
    return await fetch(`/api${path}`, {
      method,
      headers,
      credentials: 'same-origin',
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError(0, 'NETWORK_ERROR', 'Cannot reach the server. Check your connection and try again.');
  }
}

async function parseError(response: Response): Promise<ApiError> {
  let payload: { code?: string; message?: string; fieldErrors?: Record<string, string> } | null = null;
  try {
    payload = await response.json();
  } catch {
    payload = null;
  }
  return new ApiError(
    response.status,
    payload?.code ?? 'UNKNOWN_ERROR',
    payload?.message ?? `The request failed (HTTP ${response.status}).`,
    payload?.fieldErrors ?? {},
  );
}

export async function request<T>(method: Method, path: string, body?: unknown): Promise<T> {
  let response = await send(method, path, body);

  // A stale CSRF token can happen after another tab signs in or out. Refresh it once and retry.
  if (response.status === 403 && method !== 'GET') {
    const refreshed = await send('GET', '/auth/csrf');
    if (refreshed.ok) {
      response = await send(method, path, body);
    }
  }

  if (!response.ok) {
    throw await parseError(response);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}
