import { createContext, createElement, useContext } from 'react';
import type { ReactNode } from 'react';

export type ProviderKey = {
  id: number;
  providerId: number;
  name: string;
  keyPrefix: string;
  hasApiKey: boolean;
  weight: number;
  enabled: boolean;
  cooldownUntil?: string;
  lastError?: string;
  createdAt: string;
  updatedAt: string;
};

export type Provider = {
  id: number;
  name: string;
  kind: string;
  baseUrl: string;
  timeoutSeconds: number;
  enabled: boolean;
  keys: ProviderKey[];
  createdAt: string;
  updatedAt: string;
};

export type Route = {
  id: number;
  modelId: number;
  providerId: number;
  providerName: string;
  upstreamModel: string;
  priority: number;
  weight: number;
  enabled: boolean;
};

export type Model = {
  id: number;
  alias: string;
  contextWindow: number;
  enabled: boolean;
  routes: Route[];
  createdAt: string;
  updatedAt: string;
};

export type ClientKey = {
  id: number;
  name: string;
  keyPrefix: string;
  allowedModels: string[];
  enabled: boolean;
  createdAt: string;
  updatedAt: string;
  key?: string;
};

export type BreakdownBlock = {
  key: string;
  label: string;
  kind: string;
  tokens: number;
};

export type Breakdown = {
  estimated: boolean;
  estimatedPromptTokens: number;
  blocks: BreakdownBlock[];
  promptTokens: number;
  completionTokens: number;
  cachedTokens: number;
  contextWindow: number;
  remainingTokens: number;
};

export type RouteAttempt = {
  ts: string;
  providerId: number;
  providerName: string;
  keyId: number;
  keyName: string;
  upstreamModel: string;
  priority: number;
  outcome: string;
  httpStatus: number;
  error?: string;
  durationMs: number;
};

export type RequestLog = {
  id: string;
  ts: string;
  path: string;
  clientName: string;
  clientKeyId?: number;
  requestedModel: string;
  providerId?: number;
  providerName: string;
  keyId?: number;
  keyName: string;
  upstreamModel: string;
  status: string;
  httpStatus: number;
  error?: string;
  promptTokens: number;
  completionTokens: number;
  cachedTokens: number;
  ttftMs: number;
  durationMs: number;
  speedTps: number;
  reroutes: number;
  stream: boolean;
  breakdown?: Breakdown;
  routeTrace?: RouteAttempt[];
};

export type RequestStats = {
  total: number;
  completed: number;
  failed: number;
  reroutes: number;
  promptTokens: number;
  completionTokens: number;
  cachedTokens: number;
  avgDurationMs: number;
};

export type Overview = {
  stats: RequestStats;
  active: number;
  providers: number;
  models: number;
  clientKeys: number;
  recentRequests: RequestLog[];
};

export type PageResult<T> = {
  items: T[];
  total: number;
  page: number;
  size: number;
};

export type GatewayClientOptions = {
  /** 网关管理 API 基地址：独立网关用 `/admin/api`，嵌入 Plugento 管理端用 `/api/v1/admin/gateway`。 */
  baseUrl: string;
  getToken: () => string;
  onUnauthorized?: () => void;
};

export class GatewayClient {
  private readonly baseUrl: string;
  private readonly getToken: () => string;
  private readonly onUnauthorized?: () => void;

  constructor(options: GatewayClientOptions) {
    this.baseUrl = options.baseUrl.replace(/\/+$/, '');
    this.getToken = options.getToken;
    this.onUnauthorized = options.onUnauthorized;
  }

  get streamUrl(): string {
    return `${this.baseUrl}/stream`;
  }

  authHeaders(): Record<string, string> {
    const token = this.getToken();
    return token ? { Authorization: `Bearer ${token}` } : {};
  }

  async request<T>(path: string, init?: RequestInit): Promise<T> {
    const headers: Record<string, string> = {
      'Content-Type': 'application/json',
      ...this.authHeaders(),
      ...(init?.headers as Record<string, string> | undefined),
    };
    const res = await fetch(`${this.baseUrl}/${path.replace(/^\/+/, '')}`, {
      ...init,
      credentials: 'same-origin',
      headers,
    });
    if (res.status === 401) {
      this.onUnauthorized?.();
    }
    if (!res.ok) {
      const text = await res.text();
      let message = `HTTP ${res.status}`;
      try {
        const parsed = JSON.parse(text);
        message = parsed?.error?.message ?? parsed?.error ?? message;
      } catch {
        if (text) message = text;
      }
      throw new Error(message);
    }
    if (res.status === 204) {
      return undefined as T;
    }
    return (await res.json()) as T;
  }

  post<T>(path: string, body: unknown, method = 'POST'): Promise<T> {
    return this.request<T>(path, { method, body: JSON.stringify(body) });
  }
}

const GatewayClientContext = createContext<GatewayClient | null>(null);

export function GatewayClientProvider({ client, children }: { client: GatewayClient; children: ReactNode }) {
  return createElement(GatewayClientContext.Provider, { value: client }, children);
}

export function useGatewayClient(): GatewayClient {
  const client = useContext(GatewayClientContext);
  if (!client) {
    throw new Error('useGatewayClient 必须在 GatewayClientProvider 内使用');
  }
  return client;
}

export function formatNumber(value?: number | null): string {
  if (value == null) return '0';
  return value.toLocaleString('zh-CN');
}

export function formatCompact(value?: number | null): string {
  if (!value) return '0';
  if (value >= 1_000_000) return `${(value / 1_000_000).toFixed(1)}M`;
  if (value >= 1_000) return `${(value / 1_000).toFixed(1)}K`;
  return String(value);
}

export function formatDuration(ms?: number | null): string {
  if (ms == null) return '—';
  if (ms < 1000) return `${Math.round(ms)} ms`;
  return `${(ms / 1000).toFixed(2)} s`;
}

export function formatTime(value?: string | null): string {
  if (!value) return '—';
  const d = new Date(value);
  if (Number.isNaN(d.getTime())) return value;
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
}

export function formatClock(value?: string | number | null): string {
  if (value == null) return '';
  const d = new Date(value);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
}

export function truncateText(text: string, max: number): string {
  if (text.length <= max) return text;
  return `${text.slice(0, max - 1)}…`;
}
