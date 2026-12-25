export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly traceId?: string;
  readonly fieldErrors: Record<string, string>;

  constructor(
    status: number,
    code: string,
    message: string,
    fieldErrors: Record<string, string> = {},
    traceId?: string,
  ) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
    this.traceId = traceId;
  }
}

type Method = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

interface RequestOptions {
  body?: unknown;
  formData?: FormData;
  idempotencyKey?: string;
  skipRefresh?: boolean;
}

const API_BASE = '/api/v1';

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

export function createIdempotencyKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `idem-${Date.now()}-${Math.random().toString(36).slice(2, 12)}`;
}

async function send(method: Method, path: string, options: RequestOptions = {}): Promise<Response> {
  const headers: Record<string, string> = { Accept: 'application/json' };
  if (options.formData === undefined && options.body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (options.idempotencyKey) {
    headers['Idempotency-Key'] = options.idempotencyKey;
  }
  if (method !== 'GET') {
    const xsrf = readCookie('XSRF-TOKEN');
    if (xsrf) {
      headers['X-XSRF-TOKEN'] = xsrf;
    }
  }
  try {
    return await fetch(`${API_BASE}${path}`, {
      method,
      headers,
      credentials: 'same-origin',
      body: options.formData
        ? options.formData
        : options.body === undefined
          ? undefined
          : JSON.stringify(options.body),
    });
  } catch {
    throw new ApiError(0, 'NETWORK_ERROR', 'Cannot reach the server. Check your connection and try again.');
  }
}

async function parseError(response: Response): Promise<ApiError> {
  let payload: { code?: string; message?: string; traceId?: string; fieldErrors?: Record<string, string> } | null = null;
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
    payload?.traceId,
  );
}

let refreshPromise: Promise<boolean> | null = null;

async function attemptSilentRefresh(): Promise<boolean> {
  if (!refreshPromise) {
    refreshPromise = (async () => {
      try {
        const res = await send('POST', '/auth/refresh', { skipRefresh: true });
        return res.ok;
      } catch {
        return false;
      } finally {
        refreshPromise = null;
      }
    })();
  }
  return refreshPromise;
}

export async function ensureCsrfCookie(): Promise<void> {
  await send('GET', '/auth/csrf', { skipRefresh: true });
}

export async function request<T>(method: Method, path: string, options: RequestOptions = {}): Promise<T> {
  let response = await send(method, path, options);

  // Refresh CSRF cookie once if stale.
  if (response.status === 403 && method !== 'GET') {
    const cloned = response.clone();
    let code = '';
    try {
      const json = await cloned.json();
      code = json?.code ?? '';
    } catch {
      code = '';
    }
    if (code === 'FORBIDDEN' || code === '') {
      const csrfRes = await send('GET', '/auth/csrf', { skipRefresh: true });
      if (csrfRes.ok) {
        response = await send(method, path, options);
      }
    }
  }

  // Silently rotate short-lived access cookie once when expired.
  if (
    response.status === 401 &&
    !options.skipRefresh &&
    !path.startsWith('/auth/login') &&
    !path.startsWith('/auth/register') &&
    !path.startsWith('/auth/refresh')
  ) {
    const refreshed = await attemptSilentRefresh();
    if (refreshed) {
      response = await send(method, path, options);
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
