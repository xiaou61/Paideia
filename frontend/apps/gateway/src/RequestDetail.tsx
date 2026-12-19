import { Descriptions, Tag, Typography } from '@plugento/ui';
import type { Breakdown, BreakdownBlock, RequestLog } from './api';
import { formatCompact, formatDuration, formatNumber, formatTime } from './api';

const BLOCK_COLORS: Record<string, { bg: string; border: string; text: string }> = {
  system: { bg: '#ede9fe', border: '#c4b5fd', text: '#4c1d95' },
  tools: { bg: '#ccfbf1', border: '#5eead4', text: '#115e59' },
  files: { bg: '#dcfce7', border: '#86efac', text: '#166534' },
  tool_results: { bg: '#ffedd5', border: '#fdba74', text: '#9a3412' },
  rounds: { bg: '#dbeafe', border: '#93c5fd', text: '#1e40af' },
  remaining: { bg: '#f8fafc', border: '#cbd5e1', text: '#64748b' },
};

function blockColor(kind: string) {
  return BLOCK_COLORS[kind] ?? BLOCK_COLORS.rounds;
}

export function ContextBreakdownCard({ breakdown }: { breakdown: Breakdown }) {
  const promptTokens = breakdown.promptTokens || breakdown.estimatedPromptTokens || 0;
  const contextWindow = breakdown.contextWindow || 0;
  const usedPct = contextWindow > 0 ? Math.min(100, (promptTokens / contextWindow) * 100) : 0;
  const remaining = Math.max(0, contextWindow - promptTokens);
  const scale = breakdown.estimatedPromptTokens > 0 && breakdown.promptTokens > 0
    ? breakdown.promptTokens / breakdown.estimatedPromptTokens
    : 1;
  const blocks: BreakdownBlock[] = (breakdown.blocks ?? []).map((block) => ({
    ...block,
    tokens: Math.max(1, Math.round(block.tokens * scale)),
  }));
  if (remaining > 0) {
    blocks.push({ key: 'remaining', label: '剩余空间', kind: 'remaining', tokens: remaining });
  }
  const cachePct = promptTokens > 0 ? (breakdown.cachedTokens / promptTokens) * 100 : 0;

  return (
    <div className="gw-context-card">
      <div className="gw-context-head">
        <div>
          <Typography.Text strong style={{ fontSize: 14 }}>上下文窗口</Typography.Text>
          <div className="gw-context-sub">
            <span className="gw-status-dot is-ok" />
            {breakdown.estimated ? '估算用量' : '已计量'}
          </div>
        </div>
        <Tag color={usedPct > 85 ? 'orange' : 'blue'}>{usedPct.toFixed(1)}%</Tag>
      </div>
      <div className="gw-context-numbers">
        <div>
          <div className="gw-context-big">{formatCompact(promptTokens)}</div>
          <div className="gw-context-caption">
            / {contextWindow >= 1_000_000 ? `${(contextWindow / 1_000_000).toFixed(1)}M` : formatCompact(contextWindow)} token
            {' · '}已用 {usedPct.toFixed(1)}%
          </div>
        </div>
        <div style={{ textAlign: 'right' }}>
          <div className="gw-context-cache">{cachePct.toFixed(2)}%</div>
          <div className="gw-context-caption">提示词缓存命中</div>
        </div>
      </div>
      {promptTokens > 0 && (
        <div className="gw-cache-bar">
          <div className="gw-cache-fill" style={{ width: `${Math.min(100, cachePct)}%` }} />
        </div>
      )}
      {breakdown.cachedTokens > 0 && (
        <div className="gw-context-caption" style={{ marginTop: 6 }}>
          {formatNumber(breakdown.cachedTokens)} 来自缓存 · {formatNumber(Math.max(0, promptTokens - breakdown.cachedTokens))} 新增
          {breakdown.estimated ? '（分块为估算值）' : ''}
        </div>
      )}
      <div className="gw-context-blocks">
        {blocks.length === 0 ? (
          <div className="gw-context-caption">暂无上下文分块数据</div>
        ) : (
          blocks.map((block) => {
            const color = blockColor(block.kind);
            const pct = contextWindow > 0 ? (block.tokens / contextWindow) * 100 : 0;
            return (
              <div
                key={block.key}
                className="gw-context-block"
                style={{
                  flexGrow: Math.max(1, block.tokens),
                  flexBasis: '110px',
                  background: color.bg,
                  borderColor: color.border,
                  borderStyle: block.kind === 'remaining' ? 'dashed' : 'solid',
                  color: color.text,
                }}
                title={`${block.label}：${formatNumber(block.tokens)} tokens`}
              >
                <div className="gw-context-block-title">{block.label}</div>
                <div className="gw-context-block-tokens">{formatCompact(block.tokens)} · {pct.toFixed(1)}%</div>
              </div>
            );
          })
        )}
      </div>
    </div>
  );
}

export function RequestDetailContent({ log }: { log: RequestLog }) {
  const ok = log.status === 'COMPLETED';
  return (
    <div className="gw-detail">
      <Descriptions
        size="small"
        column={2}
        items={[
          { key: 'id', label: '请求 ID', children: <Typography.Text code>{log.id}</Typography.Text>, span: 2 },
          { key: 'ts', label: '时间', children: formatTime(log.ts) },
          {
            key: 'status',
            label: '状态',
            children: ok ? <Tag color="green">成功</Tag> : <Tag color="red">失败 {log.httpStatus || ''}</Tag>,
          },
          { key: 'client', label: '客户端', children: log.clientName || '—' },
          { key: 'path', label: '接口', children: <Typography.Text code>{log.path}</Typography.Text> },
          { key: 'reqModel', label: '请求模型', children: <Tag color="blue">{log.requestedModel || '—'}</Tag> },
          { key: 'upstreamModel', label: '上游模型', children: log.upstreamModel || '—' },
          { key: 'provider', label: 'Provider', children: log.providerName || '—' },
          { key: 'key', label: 'Key', children: log.keyName || '—' },
          { key: 'reroutes', label: '改道次数', children: formatNumber(log.reroutes) },
          { key: 'ttft', label: '首字延迟', children: formatDuration(log.ttftMs) },
          { key: 'duration', label: '总耗时', children: formatDuration(log.durationMs) },
          { key: 'speed', label: '速度', children: log.speedTps > 0 ? `${log.speedTps.toFixed(1)} token/s` : '—' },
          { key: 'prompt', label: 'Prompt Tokens', children: formatNumber(log.promptTokens) },
          { key: 'completion', label: 'Completion Tokens', children: formatNumber(log.completionTokens) },
          { key: 'cached', label: '缓存命中 Tokens', children: formatNumber(log.cachedTokens) },
          { key: 'stream', label: '流式', children: log.stream ? '是' : '否' },
        ]}
      />
      {log.error && (
        <div className="gw-error-box">
          <Typography.Text type="danger" style={{ fontSize: 12, wordBreak: 'break-all' }}>
            {log.error}
          </Typography.Text>
        </div>
      )}
      {log.breakdown && <ContextBreakdownCard breakdown={log.breakdown} />}
      {log.routeTrace && log.routeTrace.length > 0 && (
        <div className="gw-trace">
          <Typography.Text strong style={{ fontSize: 13 }}>
            路由轨迹
          </Typography.Text>
          <div className="gw-trace-list">
            {log.routeTrace.map((attempt, index) => (
              <div className="gw-trace-item" key={`${attempt.ts}-${index}`}>
                <span className="gw-trace-index">{index + 1}</span>
                <div style={{ flex: 1, minWidth: 0 }}>
                  <div className="gw-trace-title">
                    {attempt.providerName}
                    <span className="gw-trace-arrow">→</span>
                    {attempt.upstreamModel}
                    <Tag
                      style={{ marginInlineStart: 8 }}
                      color={attempt.outcome === 'success' ? 'green' : attempt.outcome === 'canceled' ? 'default' : 'orange'}
                    >
                      {attempt.outcome}
                      {attempt.httpStatus ? ` · HTTP ${attempt.httpStatus}` : ''}
                    </Tag>
                  </div>
                  <div className="gw-trace-sub">
                    Key：{attempt.keyName || '—'} · 优先级 {attempt.priority} · {formatDuration(attempt.durationMs)}
                  </div>
                  {attempt.error && <div className="gw-trace-error">{attempt.error}</div>}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
