import type { LoginResult } from './types';

export const TOKEN_KEY = 'plugento.accessToken';

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function setToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token);
}

export function clearToken(): void {
  localStorage.removeItem(TOKEN_KEY);
}

async function errorMessage(response: Response): Promise<string> {
  let message = `请求失败（HTTP ${response.status}）`;
  try {
    const body = await response.json();
    if (body?.error) message = body.error;
  } catch {
    // 忽略非 JSON 错误体
  }
  return message;
}

export async function apiRequest<T>(path: string, token: string | null, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(init?.headers ?? {}),
    },
  });
  if (!response.ok) {
    throw new Error(await errorMessage(response));
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

export async function apiLogin(username: string, password: string): Promise<LoginResult> {
  return apiRequest<LoginResult>('/api/v1/auth/login', null, {
    method: 'POST',
    body: JSON.stringify({ username, password }),
  });
}

/** 以 multipart/form-data 上传（FormData 的 Content-Type 由浏览器自己带 boundary，不能手动设置）。 */
export async function uploadForm<T>(path: string, token: string, form: FormData): Promise<T> {
  const response = await fetch(path, {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}` },
    body: form,
  });
  if (!response.ok) {
    throw new Error(await errorMessage(response));
  }
  return (await response.json()) as T;
}
