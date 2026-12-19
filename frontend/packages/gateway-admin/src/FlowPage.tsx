import { useCallback, useEffect, useRef, useState } from 'react';
import {
  Badge,
  Button,
  Drawer,
  Flex,
  Tag,
  Typography,
} from '@plugento/ui';
import type {
  BreakdownBlock,
  Overview,
  Provider,
  RequestLog,
} from './api';
import {
  formatCompact,
  formatDuration,
  formatNumber,
  formatClock,
  truncateText,
  useGatewayClient,
} from './api';
import { RequestDetailContent } from './RequestDetail';

type FlowStage = 'started' | 'routed' | 'streaming' | 'done' | 'failed';

type FlowState = {
  id: string;
  clientName: string;
  requestedModel: string;
  stream?: boolean;
  stage: FlowStage;
  providerId?: number;
  providerName?: string;
  upstreamModel?: string;
  keyName?: string;
  reroutes?: number;
  ttftMs?: number;
  durationMs?: number;
  speedTps?: number;
  promptTokens?: number;
  completionTokens?: number;
  cachedTokens?: number;
  error?: string;
  contextWindow?: number;
  estimatedPromptTokens?: number;
  blocks?: BreakdownBlock[];
  httpStatus?: number;
  startedAt: number;
};

type FlowEvent = {
  type: string;
  ts: string;
  data: Record<string, any>;
};

const CLIENT_SLOTS = [
  { title: 'Plugento Agent', sub: '工作台 / Native' },
  { title: '外部运行底座', sub: 'Claude · Codex · Pi' },
  { title: 'OpenAI 客户端', sub: '兼容 /v1 调用' },
];

function clientSlot(name: string): number {
  const lower = (name || '').toLowerCase();
  if (/claude|codex|\bpi\b|外部/.test(lower)) return 1;
  if (/plugento/.test(lower)) return 0;
  return 2;
}

function clientPath(slot: number): string {
  const cy = [82, 196, 310][slot] ?? 196;
  return `M 210 ${cy} C 280 ${cy}, 290 196, 360 196`;
}

function providerCenterY(index: number, count: number): number {
  if (count <= 1) return 196;
  return 56 + index * (280 / (count - 1));
}

function providerPath(index: number, count: number): string {
  const py = providerCenterY(index, count);
  return `M 640 196 C 710 196, 710 ${py}, 760 ${py}`;
}

function stageColor(stage: FlowStage): string {
  switch (stage) {
    case 'done':
      return '#16a34a';
    case 'failed':
      return '#dc2626';
    case 'streaming':
      return '#2563eb';
    case 'routed':
      return '#4f46e5';
    default:
      return '#60a5fa';
  }
}

export default function FlowPage() {
  const client = useGatewayClient();
  const [providers, setProviders] = useState<Provider[]>([]);
  const [overview, setOverview] = useState<Overview | null>(null);
  const [flows, setFlows] = useState<FlowState[]>([]);
  const [live, setLive] = useState(false);
  const [detail, setDetail] = useState<RequestLog | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [selectedFlow, setSelectedFlow] = useState<FlowState | null>(null);
  const refreshTimer = useRef<number | null>(null);
  const timersRef = useRef<number[]>([]);

  const loadData = useCallback(async () => {
    try {
      const [ov, ps] = await Promise.all([
        client.request<Overview>('/overview'),
        client.request<Provider[]>('/providers'),
      ]);
      setOverview(ov);
      setProviders(ps);
    } catch {
      // 401 由客户端 onUnauthorized 处理
    }
  }, [client]);

  const scheduleRefresh = useCallback(() => {
    if (refreshTimer.current) return;
    refreshTimer.current = window.setTimeout(() => {
      refreshTimer.current = null;
      void loadData();
    }, 350);
  }, [loadData]);

  useEffect(() => {
    void loadData();
    return () => {
      if (refreshTimer.current) window.clearTimeout(refreshTimer.current);
      timersRef.current.forEach((t) => window.clearTimeout(t));
    };
  }, [loadData]);

  useEffect(() => {
    const controller = new AbortController();
    let retryTimer: number | null = null;

    const upsertFlow = (id: string, updater: (flow: FlowState) => FlowState, create?: FlowState) => {
      setFlows((prev) => {
        const index = prev.findIndex((f) => f.id === id);
        if (index < 0) {
          return create ? [...prev.slice(-11), create] : prev;
        }
        const next = [...prev];
        next[index] = updater(next[index]);
        return next;
      });
    };

    const removeLater = (id: string, delay: number) => {
      const timer = window.setTimeout(() => {
        setFlows((prev) => prev.filter((f) => f.id !== id));
      }, delay);
      timersRef.current.push(timer);
    };

    const handleEvent = (event: FlowEvent) => {
      const data = event.data || {};
      const id = String(data.id ?? '');
      if (!id) return;
      const now = Date.now();
      if (event.type === 'request.started') {
        setFlows((prev) => [
          ...prev.slice(-11),
          {
            id,
            clientName: String(data.clientName ?? 'OpenAI 客户端'),
            requestedModel: String(data.requestedModel ?? ''),
            stream: Boolean(data.stream),
            stage: 'started',
            startedAt: now,
          },
        ]);
        return;
      }
      if (event.type === 'route.decided') {
        upsertFlow(
          id,
          (flow) => ({
            ...flow,
            stage: 'routed',
            providerId: Number(data.providerId),
            providerName: String(data.providerName ?? ''),
            upstreamModel: String(data.upstreamModel ?? ''),
            keyName: String(data.keyName ?? ''),
            reroutes: Math.max(0, Number(data.attempt ?? 1) - 1),
          }),
          {
            id,
            clientName: 'OpenAI 客户端',
            requestedModel: String(data.requestedModel ?? ''),
            stage: 'routed',
            providerId: Number(data.providerId),
            providerName: String(data.providerName ?? ''),
            upstreamModel: String(data.upstreamModel ?? ''),
            keyName: String(data.keyName ?? ''),
            reroutes: Math.max(0, Number(data.attempt ?? 1) - 1),
            startedAt: now,
          },
        );
        return;
      }
      if (event.type === 'upstream.first_token') {
        upsertFlow(id, (flow) => ({ ...flow, stage: 'streaming', ttftMs: Number(data.ttftMs ?? 0) }));
        return;
      }
      if (event.type === 'request.completed' || event.type === 'request.failed') {
        const failed = event.type === 'request.failed';
        upsertFlow(id, (flow) => ({
          ...flow,
          stage: failed ? 'failed' : 'done',
          providerId: data.providerId != null ? Number(data.providerId) : flow.providerId,
          providerName: String(data.providerName ?? flow.providerName ?? ''),
          upstreamModel: String(data.upstreamModel ?? flow.upstreamModel ?? ''),
          keyName: String(data.keyName ?? flow.keyName ?? ''),
          ttftMs: data.ttftMs != null ? Number(data.ttftMs) : flow.ttftMs,
          durationMs: Number(data.durationMs ?? 0),
          speedTps: Number(data.speedTps ?? 0),
          promptTokens: Number(data.promptTokens ?? 0),
          completionTokens: Number(data.completionTokens ?? 0),
          cachedTokens: Number(data.cachedTokens ?? 0),
          reroutes: Number(data.reroutes ?? flow.reroutes ?? 0),
          error: String(data.error ?? ''),
          contextWindow: data.contextWindow != null ? Number(data.contextWindow) : undefined,
          estimatedPromptTokens: data.estimatedPromptTokens != null ? Number(data.estimatedPromptTokens) : undefined,
          blocks: Array.isArray(data.blocks) ? (data.blocks as BreakdownBlock[]) : undefined,
          httpStatus: Number(data.httpStatus ?? 0),
        }));
        removeLater(id, 9000);
        scheduleRefresh();
      }
    };

    const connect = async () => {
      try {
        const res = await fetch(client.streamUrl, {
          headers: client.authHeaders(),
          signal: controller.signal,
        });
        if (!res.ok || !res.body) {
          throw new Error('stream unavailable');
        }
        setLive(true);
        const reader = res.body.getReader();
        const decoder = new TextDecoder();
        let buffer = '';
        for (;;) {
          const { done, value } = await reader.read();
          if (done) break;
          buffer += decoder.decode(value, { stream: true });
          let idx = buffer.indexOf('\n\n');
          while (idx >= 0) {
            const chunk = buffer.slice(0, idx);
            buffer = buffer.slice(idx + 2);
            for (const line of chunk.split('\n')) {
              if (line.startsWith('data:')) {
                try {
                  handleEvent(JSON.parse(line.slice(5).trim()) as FlowEvent);
                } catch {
                  // 忽略坏行
                }
              }
            }
            idx = buffer.indexOf('\n\n');
          }
        }
        setLive(false);
      } catch {
        setLive(false);
        if (!controller.signal.aborted) {
          retryTimer = window.setTimeout(() => void connect(), 2500);
        }
      }
    };
    void connect();
    return () => {
      controller.abort();
      if (retryTimer) window.clearTimeout(retryTimer);
    };
  }, [client, scheduleRefresh]);

  const slots = providers.slice(0, 4);
  const animating = flows.slice(-6);
  const runningFlows = flows.filter((f) => f.stage === 'started' || f.stage === 'routed' || f.stage === 'streaming');
  const providerSlotIndex = (providerId?: number) => slots.findIndex((p) => p.id === providerId);
  const activeClientSlots = new Set(animating.map((f) => clientSlot(f.clientName)));
  const activeProviderIds = new Set(
    animating.filter((f) => f.providerId != null).map((f) => Number(f.providerId)),
  );
  const latestFlow = flows.length > 0 ? flows[flows.length - 1] : null;
  const stats = overview?.stats;

  const openRequest = async (id: string) => {
    setDetailLoading(true);
    try {
      setDetail(await client.request<RequestLog>(`/requests/${id}`));
    } catch {
      // 忽略
    } finally {
      setDetailLoading(false);
    }
  };

  const statCards = [
    { label: '总请求', value: formatNumber(stats?.total), sub: `${formatNumber(stats?.completed)} 成功 / ${formatNumber(stats?.failed)} 失败` },
    { label: '改道', value: formatNumber(stats?.reroutes), sub: '首字节前自动切换上游' },
    { label: '活跃请求', value: formatNumber(overview?.active), sub: `Provider ${overview?.providers ?? 0} · 模型 ${overview?.models ?? 0}` },
    { label: 'Prompt Tokens', value: formatCompact(stats?.promptTokens), sub: `缓存命中 ${formatCompact(stats?.cachedTokens)}` },
    { label: 'Completion Tokens', value: formatCompact(stats?.completionTokens), sub: `平均耗时 ${formatDuration(stats?.avgDurationMs)}` },
  ];

  return (
    <div className="gw-flow-page">
      <div className="gw-stat-grid">
        {statCards.map((card) => (
          <div className="gw-stat-card" key={card.label}>
            <div className="gw-stat-label">{card.label}</div>
            <div className="gw-stat-value">{card.value}</div>
            <div className="gw-stat-sub">{card.sub}</div>
          </div>
        ))}
      </div>

      <div className="gw-panel gw-flow-panel">
        <div className="gw-panel-head">
          <div>
            <Flex align="center" gap={8}>
              <Typography.Title level={5} style={{ margin: 0 }}>
                路由流转
              </Typography.Title>
              <span className="gw-live-tag">
                <span className={`gw-status-dot ${live ? 'is-ok' : 'is-off'}`} />
                {live ? '实时 · 网关正在做的决定' : '连接中…'}
              </span>
            </Flex>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              每个请求依次经过 客户端 → 网关决策 → Provider / Key → 上游模型
            </Typography.Text>
          </div>
          <Flex align="center" gap={8}>
            <Button size="small" onClick={() => void loadData()}>
              刷新
            </Button>
          </Flex>
        </div>

        <div className="gw-flow-canvas">
          <svg viewBox="0 0 1000 400" className="gw-flow-svg" role="img" aria-label="实时路由流转图">
            <defs>
              <marker id="gw-arrow" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
                <path d="M 0 0 L 10 5 L 0 10 z" fill="#cbd5e1" />
              </marker>
            </defs>

            {CLIENT_SLOTS.map((_, index) => (
              <path key={`base-c-${index}`} d={clientPath(index)} className="gw-edge-base" markerEnd="url(#gw-arrow)" />
            ))}
            {slots.map((_, index) => (
              <path
                key={`base-p-${index}`}
                d={providerPath(index, slots.length)}
                className="gw-edge-base"
                markerEnd="url(#gw-arrow)"
              />
            ))}

            {animating.map((flow) => {
              const color = stageColor(flow.stage);
              const cSlot = clientSlot(flow.clientName);
              const cPath = clientPath(cSlot);
              const pIndex = providerSlotIndex(flow.providerId);
              const pPath = pIndex >= 0 ? providerPath(pIndex, slots.length) : null;
              return (
                <g key={`flow-${flow.id}`}>
                  <path d={cPath} fill="none" stroke={color} strokeWidth={2.4} strokeDasharray="7 7" className="gw-edge-active" />
                  <circle r={4.5} fill={color}>
                    <animateMotion dur="1.05s" repeatCount="indefinite" path={cPath} />
                  </circle>
                  {pPath && (
                    <>
                      <path d={pPath} fill="none" stroke={color} strokeWidth={2.4} strokeDasharray="7 7" className="gw-edge-active" />
                      <circle r={4.5} fill={color}>
                        <animateMotion dur="1.15s" repeatCount="indefinite" path={pPath} />
                      </circle>
                    </>
                  )}
                </g>
              );
            })}

            {CLIENT_SLOTS.map((client, index) => {
              const cy = [82, 196, 310][index];
              const active = activeClientSlots.has(index);
              return (
                <g key={client.title}>
                  <rect
                    x={20}
                    y={cy - 30}
                    width={190}
                    height={60}
                    rx={12}
                    fill={active ? '#eff6ff' : '#ffffff'}
                    stroke={active ? '#2563eb' : '#e2e8f0'}
                    strokeWidth={active ? 1.6 : 1}
                  />
                  <text x={36} y={cy - 6} className="gw-svg-title">
                    {client.title}
                  </text>
                  <text x={36} y={cy + 14} className="gw-svg-sub">
                    {client.sub}
                  </text>
                </g>
              );
            })}

            <g>
              <rect
                x={360}
                y={116}
                width={280}
                height={160}
                rx={22}
                fill={runningFlows.length > 0 ? '#eff6ff' : '#f8fafc'}
                stroke={runningFlows.length > 0 ? '#2563eb' : '#b5d4f4'}
                strokeWidth={runningFlows.length > 0 ? 2 : 1.3}
                className={runningFlows.length > 0 ? 'gw-gateway-pulse' : undefined}
              />
              <text x={500} y={156} textAnchor="middle" className="gw-svg-gateway-title">
                plugento-gateway
              </text>
              <text x={500} y={182} textAnchor="middle" className="gw-svg-sub">
                Go 单二进制 · 流式代理
              </text>
              <text x={500} y={214} textAnchor="middle" className="gw-svg-decision">
                {runningFlows.length > 0
                  ? `正在决策 ${truncateText(runningFlows[runningFlows.length - 1].requestedModel, 22)}`
                  : latestFlow
                    ? `最近：${truncateText(latestFlow.requestedModel, 20)} → ${truncateText(latestFlow.providerName || '—', 12)}`
                    : '等待请求'}
              </text>
              <text x={500} y={240} textAnchor="middle" className="gw-svg-sub">
                {runningFlows.length > 0 ? `${runningFlows.length} 个请求进行中` : '优先级 · 多 Key · 回退 · 熔断'}
              </text>
            </g>

            {slots.length === 0 && (
              <g>
                <rect x={760} y={164} width={220} height={64} rx={12} fill="#f8fafc" stroke="#cbd5e1" strokeDasharray="4 4" />
                <text x={870} y={190} textAnchor="middle" className="gw-svg-sub">
                  还没有配置 Provider
                </text>
                <text x={870} y={208} textAnchor="middle" className="gw-svg-sub">
                  在「Provider 与 Key」新增
                </text>
              </g>
            )}
            {slots.map((provider, index) => {
              const py = providerCenterY(index, slots.length);
              const activeFlow = [...animating].reverse().find((f) => f.providerId === provider.id);
              const active = activeProviderIds.has(provider.id);
              const done = activeFlow?.stage === 'done';
              const failed = activeFlow?.stage === 'failed';
              const stroke = failed ? '#dc2626' : done ? '#16a34a' : active ? '#2563eb' : '#e2e8f0';
              const fill = failed ? '#fef2f2' : done ? '#f0fdf4' : active ? '#eff6ff' : '#ffffff';
              let sub = `${provider.keys.length} 个 Key`;
              if (activeFlow?.stage === 'streaming') {
                sub = `生成中 · 首字 ${formatDuration(activeFlow.ttftMs)}`;
              } else if (done) {
                sub = `${formatDuration(activeFlow?.durationMs)} · ${(activeFlow?.speedTps ?? 0).toFixed(0)} tok/s`;
              } else if (failed) {
                sub = `失败 · ${truncateText(activeFlow?.error || '上游错误', 22)}`;
              } else if (activeFlow?.upstreamModel) {
                sub = `→ ${truncateText(activeFlow.upstreamModel, 22)}`;
              }
              return (
                <g key={provider.id}>
                  <title>{`${provider.name} · ${provider.baseUrl}`}</title>
                  <rect
                    x={760}
                    y={py - 32}
                    width={220}
                    height={64}
                    rx={12}
                    fill={fill}
                    stroke={stroke}
                    strokeWidth={active ? 1.6 : 1}
                  />
                  <text x={776} y={py - 7} className="gw-svg-title">
                    {truncateText(provider.name, 18)}
                  </text>
                  <text x={776} y={py + 13} className="gw-svg-sub">
                    {sub}
                  </text>
                </g>
              );
            })}
          </svg>
        </div>
      </div>

      <div className="gw-panel">
        <div className="gw-panel-head">
          <div>
            <Typography.Title level={5} style={{ margin: 0 }}>
              最近请求是怎么路由的
            </Typography.Title>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              点击任意一条请求查看完整路由轨迹与上下文窗口
            </Typography.Text>
          </div>
          <Badge status={live ? 'success' : 'default'} text={live ? '实时更新' : '未连接'} />
        </div>

        <div className="gw-flow-feed">
          {runningFlows.map((flow) => (
            <div
              key={flow.id}
              className="gw-flow-row is-running"
              onClick={() => setSelectedFlow(flow)}
            >
              <div className="gw-flow-row-head">
                <Flex align="center" gap={8}>
                  <span className="gw-status-dot is-running" />
                  <span className="gw-flow-row-title">
                    {flow.clientName} 请求 {flow.requestedModel || '…'}
                  </span>
                  {flow.stage === 'started' && <Tag color="blue">决策中</Tag>}
                  {flow.stage === 'routed' && <Tag color="geekblue">已选路</Tag>}
                  {flow.stage === 'streaming' && <Tag color="cyan">流式生成中</Tag>}
                </Flex>
                <span className="gw-mono gw-cell-sub">{formatClock(flow.startedAt)}</span>
              </div>
              <div className="gw-flow-row-desc">
                {flow.providerName
                  ? `由 ${flow.providerName} 提供 · 上游模型 ${flow.upstreamModel || '—'} · Key ${flow.keyName || '—'}`
                  : '网关正在选择 Provider 与 Key…'}
              </div>
            </div>
          ))}
          {(overview?.recentRequests ?? []).map((log) => (
            <div
              key={log.id}
              className="gw-flow-row"
              onClick={() => void openRequest(log.id)}
            >
              <div className="gw-flow-row-head">
                <Flex align="center" gap={8} style={{ minWidth: 0 }}>
                  <span className={`gw-status-dot ${log.status === 'COMPLETED' ? 'is-ok' : 'is-error'}`} />
                  <span className="gw-flow-row-title">
                    {log.clientName || '客户端'} 请求 {log.requestedModel || '—'}：由 {log.providerName || '—'} 提供，上游模型 {log.upstreamModel || '—'}
                  </span>
                  {log.reroutes > 0 && <Tag color="orange">改道 {log.reroutes}</Tag>}
                  {!log.stream && <Tag>非流式</Tag>}
                </Flex>
                <span className="gw-mono gw-cell-sub">{formatClock(log.ts)}</span>
              </div>
              <div className="gw-flow-row-desc">
                {log.status === 'COMPLETED'
                  ? `以 ${formatDuration(log.durationMs)} 完成 · 首字 ${formatDuration(log.ttftMs)} · ${(log.speedTps || 0).toFixed(0)} token/秒 · ${formatNumber(log.promptTokens)} + ${formatNumber(log.completionTokens)} tokens · 缓存命中 ${formatNumber(log.cachedTokens)}`
                  : `失败（HTTP ${log.httpStatus || '—'}）：${truncateText(log.error || '上游错误', 120)}`}
              </div>
            </div>
          ))}
          {runningFlows.length === 0 && (overview?.recentRequests ?? []).length === 0 && (
            <div className="gw-empty-feed">
              还没有请求。把 Plugento 模型配置或运行底座指向 <code>http://&lt;网关地址&gt;/v1</code> 后即可在这里看到实时流转。
            </div>
          )}
        </div>
      </div>

      <Drawer
        title="请求详情"
        width={720}
        open={detail !== null || detailLoading}
        onClose={() => setDetail(null)}
        destroyOnHidden
      >
        {detail ? <RequestDetailContent log={detail} /> : <Typography.Text type="secondary">加载中…</Typography.Text>}
      </Drawer>
      <Drawer
        title="实时请求决策"
        width={560}
        open={selectedFlow !== null}
        onClose={() => setSelectedFlow(null)}
        destroyOnHidden
      >
        {selectedFlow && (
          <div className="gw-detail">
            <div className="gw-context-head">
              <div>
                <Typography.Text strong>请求 {selectedFlow.requestedModel || '—'}</Typography.Text>
                <div className="gw-context-sub">
                  <span className={`gw-status-dot ${selectedFlow.stage === 'failed' ? 'is-error' : 'is-running'}`} />
                  {selectedFlow.stage === 'started' && '网关决策中'}
                  {selectedFlow.stage === 'routed' && '已选择 Provider / Key'}
                  {selectedFlow.stage === 'streaming' && '上游已返回首字'}
                  {selectedFlow.stage === 'done' && '已完成'}
                  {selectedFlow.stage === 'failed' && '失败'}
                </div>
              </div>
            </div>
            <div className="gw-live-detail-list">
              <div><span>客户端</span><strong>{selectedFlow.clientName}</strong></div>
              <div><span>Provider</span><strong>{selectedFlow.providerName || '—'}</strong></div>
              <div><span>上游模型</span><strong>{selectedFlow.upstreamModel || '—'}</strong></div>
              <div><span>Key</span><strong>{selectedFlow.keyName || '—'}</strong></div>
              <div><span>改道次数</span><strong>{selectedFlow.reroutes ?? 0}</strong></div>
              <div><span>首字 / 总耗时</span><strong>{formatDuration(selectedFlow.ttftMs)} / {formatDuration(selectedFlow.durationMs)}</strong></div>
              <div><span>Token</span><strong>{formatNumber(selectedFlow.promptTokens)} + {formatNumber(selectedFlow.completionTokens)}（缓存 {formatNumber(selectedFlow.cachedTokens)}）</strong></div>
              {selectedFlow.error && <div><span>错误</span><strong style={{ color: '#dc2626' }}>{selectedFlow.error}</strong></div>}
            </div>
            {selectedFlow.blocks && selectedFlow.blocks.length > 0 && selectedFlow.contextWindow ? (
              <div className="gw-context-card">
                <div className="gw-context-head">
                  <div>
                    <Typography.Text strong style={{ fontSize: 14 }}>上下文窗口</Typography.Text>
                    <div className="gw-context-sub">
                      <span className="gw-status-dot is-ok" />
                      {selectedFlow.estimatedPromptTokens ? '估算用量' : '已计量'}
                    </div>
                  </div>
                </div>
                <div className="gw-context-numbers">
                  <div>
                    <div className="gw-context-big">{formatCompact(selectedFlow.promptTokens || selectedFlow.estimatedPromptTokens)}</div>
                    <div className="gw-context-caption">
                      / {selectedFlow.contextWindow >= 1_000_000 ? `${(selectedFlow.contextWindow / 1_000_000).toFixed(1)}M` : formatCompact(selectedFlow.contextWindow)} token
                    </div>
                  </div>
                </div>
                <div className="gw-context-blocks">
                  {selectedFlow.blocks.map((block) => (
                    <div key={block.key} className={`gw-context-block gw-kind-${block.kind}`} title={`${block.label}：${formatNumber(block.tokens)} tokens`}>
                      <div className="gw-context-block-title">{block.label}</div>
                      <div className="gw-context-block-tokens">{formatCompact(block.tokens)}</div>
                    </div>
                  ))}
                </div>
              </div>
            ) : null}
          </div>
        )}
      </Drawer>
    </div>
  );
}
