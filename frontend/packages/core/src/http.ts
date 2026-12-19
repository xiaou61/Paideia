import type { LoginResult } from './types';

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

/**
 * 统一 API 请求：认证走同源 HttpOnly Cookie 会话，前端不保存/不传递任何 Token。
 * `_token` 参数保留为占位以兼容现有调用点签名，不再发送 Authorization 头。
 */
export async function apiRequest<T>(path: string, _token: string | null, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    ...init,
    credentials: 'same-origin',
    headers: {
      'Content-Type': 'application/json',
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

/** 以 multipart/form-data 上传（Cookie 会话同源自动携带，不手动设置 Content-Type）。 */
export async function uploadForm<T>(path: string, _token: string, form: FormData): Promise<T> {
  const response = await fetch(path, {
    method: 'POST',
    credentials: 'same-origin',
    body: form,
  });
  if (!response.ok) {
    throw new Error(await errorMessage(response));
  }
  return (await response.json()) as T;
}
