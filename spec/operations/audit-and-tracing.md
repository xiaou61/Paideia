# 07 · 审计与运行追踪

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19

审计与追踪是两条**相互独立**的管线：审计回答“谁在什么时候做了什么、结果如何、改了什么”（合规与操作追溯，同步强一致、长期保留）；追踪回答“一次 Agent 运行内部每一步花了多久、模型与工具做了什么、为什么失败”（诊断与性能，异步高吞吐、分级保留并兼容 OTLP）。

---

## 第一部分：管理员操作审计

### 1. 写入链路

```
HTTP 请求
  │
  ├─ AuditRequestCachingFilter：仅对 JSON 请求体缓存（ContentCachingRequestWrapper，64KB 上限）
  │
  ├─ AuthFilter：解析 Principal（未登录/无权限在此直接返回，不进入拦截器）
  │
  ├─ Controller @AuditAction("xxx")   ── 手动认证事件在 AuthController 直接写 AuditLogService
  │       │
  │       ├─ Service 层：AuditChanges.set(before, after) 记录业务字段前后差异（ThreadLocal）
  │       ├─ 可选：request.setAttribute("plugento.audit.targetId", runId)
  │       │
  │       ▼
  └─ AuditLogInterceptor.afterCompletion：组装 audit_logs 并写入（失败只 warn，不影响业务）
         ├─ 操作者：id / username / displayName / role
         ├─ 动作动作清单 + 中文 description（审计动作映射）
         ├─ HTTP 方法、路径、状态码、成功与否、错误信息、IP、UA
         ├─ requestJson：请求体经 WebAuditSupport 脱敏（password/token/secret/apiKey/privateKey 等 → ******）
         ├─ changesJson：AuditChanges 的 before/after，同样脱敏与截断
         └─ 清理 AuditChanges ThreadLocal，防止线程复用串味
```

- 全局认证事件（登录/登录失败/刷新/刷新失败/退出）写 `workspace_id=0`；管理端审计查询可见全局事件 + 当前工作区事件。
- 审计动作共 28 个（认证 5 + 业务 23），完整清单见 [api/api.md](../api/api.md#6-审计动作清单)。
- `run.start` 通过请求属性 `plugento.audit.targetId` 回填 `runId`，使运行记录与操作日志可以互链。
- 登录失败时记录尝试的用户名（如有）、IP、UA 与失败原因；密码绝不出现在 `requestJson`/`changesJson`。

### 2. 查询与展示

- 接口：`GET /api/v1/admin/audit-logs?page=&size=&keyword=&action=&success=`；`keyword` 模糊匹配操作人、描述、动作、路径、targetId；分页见 [api/api.md](../api/api.md)。
- 管理端「操作日志」页：统一 `PagedTable`（每页 10/20/50 + 总数 + 跳页），筛选区含动作下拉（中文标签）、关键字、成功/失败；列：时间、操作人（姓名/账号/角色）、动作（中文）、描述、目标（targetType/targetId）、方法与路径、状态码/成功徽标、IP、操作「查看」。
- **详情抽屉**：基础信息 `Descriptions` + 请求参数（脱敏 JSON 格式化）+ 变更前后对比（before/after）+ 错误信息 + User-Agent；若 targetType=run 且 targetId 存在，可点击“查看运行追踪”打开运行详情抽屉的对应 Tab；运行详情里的审计 Tab 也可反跳审计详情。

### 3. 脱敏与截断（`WebAuditSupport`）

- 敏感键（大小写不敏感、含嵌套 JSON 递归）：`password`、`passwordHash`、`token`、`accessToken`、`refreshToken`、`secret`、`apiKey`、`privateKey`、`authorization`、`cookie` 等 → `******`。
- 扩展配置类 secret 字段只保留“已配置/空”语义，不回传真实值到审计。
- 单字符串截断 400 字符、整个 JSON 截断 4000 字符，避免审计表膨胀和存放大对象。

---

## 第二部分：Agent 运行追踪（Run Tracing）

### 4. 设计目标与原则

1. **热路径只入队**：`TraceRecorder` 在 LLM/工具循环中只做轻量组装与入队，队列满时计数丢弃，绝不阻塞模型/工具主流程。
2. **业务状态与轨迹分析拆分**：`runs`/`usage_records`/`audit_logs` 留在业务 MySQL 同步强一致；轨迹写独立 `trace_*` 表（MVP 同实例独立 Hikari 连接池 `TraceJdbc`，可通过 `PLUGENTO_TRACE_DB_URL` 切到独立库/Schema）。
3. **队列用 Redis Streams**：多实例共享、Consumer Group、`XAUTOCLAIM` 接管 pending、`XACK` + 近似 `XTRIM`；未配置 Redis 时自动退回有界内存队列（本地/测试）。
4. **批量落库**：Worker 批量消费（默认 200 条 / 200ms），`TraceStoreWriter` 批量 `INSERT IGNORE`（span/event 幂等）与 UPSERT `trace_runs`。
5. **标准兼容**：内部模型字段对齐 OpenTelemetry `trace_id/span_id/parent_span_id` 与 GenAI 语义约定，对外提供 OTLP 接收端点。
6. **分级保留 + 采样**：原始明细 7 天 / 步骤摘要 30 天 / Run 汇总 90 天；健康成功 span 采样，摘要、关键事件、非成功 span 始终保留。

### 5. 架构图与业务流程图

![Agent 运行追踪技术架构](../architecture/diagrams/agent-run-tracing-architecture.svg)

![Agent 运行追踪业务流程](../architecture/diagrams/agent-run-tracing-business-flow.svg)

### 6. 组件一览

| 组件 | 位置 | 职责 |
| --- | --- | --- |
| `TraceRecorder`（API） | `plugento-kernel-api` `kernel.api.trace` | 槽位无关接口：`startRun`、`span`、`event`、`finishRun` 等 |
| `TraceRecorderImpl` | `kernel.trace` | 采样决策、组装消息、入队；维护 `sampledOutCount()` 丢弃计数 |
| `TraceTransport` / `RedisStreamTraceTransport` / `MemoryTraceTransport` | `kernel.trace` | 生产 XADD/消费组；无 Redis 时有界内存队列 |
| `TraceTransportConfiguration` | `kernel.trace` | 根据 `PLUGENTO_TRACE_REDIS_URL` 选择实现 |
| `TraceWorker` | `kernel.trace` | 虚拟线程后台消费，批量交给 Writer |
| `TraceStoreWriter` | `kernel.trace` | 批量 `INSERT IGNORE` span/event，UPSERT `trace_runs`；单批默认 200（分片原则 ≤1000） |
| `TraceJdbc` / `TraceProperties` | `kernel.trace` | 独立 Hikari 连接池与配置 |
| `TraceQueryService` | `kernel.trace` | 管理端读：Run trace 聚合、步骤（优先 span，回退 `run_steps`） |
| `TraceRetentionService` / `TraceRetentionScheduler` | `kernel.trace` | 7/30/90 分级清理，默认每 30 分钟 |
| `TraceOtlpIngestor` + HTTP 控制器 + gRPC `TraceService` | `plugento-web` | OTLP JSON/Protobuf/gRPC 接收、鉴权、映射到 `TraceRecorder` |
| `ChatService` / `ToolGatewayImpl` | `kernel.application` | 热路径埋点：LLM_CALL / TOOL_CALL span；run.started / confirmation.required / confirmation.decided / run.finished 事件 |

### 7. 数据模型、状态与保留

表结构与索引见 [architecture/data-model.md](../architecture/data-model.md#14-运行追踪plugento-kernel-tracejdbc3-张)。

- `trace_runs`：每次 Run 一行摘要（状态、模型、tokens、耗时、错误、trace_id、起止时间）。
- `trace_spans`：LLM_CALL、TOOL_CALL 及 OTLP_SPAN；`seq` 内存递增用于排序，确认 stepId 使用 seq；`request_summary/response_summary/attributes_json` 存截断摘要。
- `trace_events`：`run.started`、`confirmation.required`、`confirmation.decided`、`run.finished`、`error` 等；对外 OTLP 上报按其 event/span 映射。
- 幂等键：span `span_id` 唯一、event `event_id` 唯一，写入 `INSERT IGNORE` 可安全重放。

| 数据 | 7 天后 | 30 天后 | 90 天后 |
| --- | --- | --- | --- |
| `trace_events` | 删除 | — | — |
| `trace_spans` 摘要列 | 置空（保留行） | 删除行 | — |
| `trace_runs` | — | — | 删除 |

### 8. 采样（Head 采样，已启用）

- 配置：`PLUGENTO_TRACE_SAMPLING_ENABLED`（默认 `true`）、`PLUGENTO_TRACE_SAMPLING_RATE`（默认 `0.2`）。
- 策略：按 `trace_id` 哈希做确定性 Head 采样，同一条 trace 的判定稳定；**始终保留**：`trace_runs` 摘要、`run.*`/`confirmation.*`/`error` 等关键事件、任何非 `SUCCESS` span（失败/拒绝/取消/UNSET 均保留）；健康且 `SUCCESS` 的 span 只有命中采样才写入，未命中丢弃。
- 计数：`TraceRecorderImpl.sampledOutCount()` 可观测被丢弃数量（后续接指标系统）。
- 管理端暂无采样率可视化配置，需通过环境变量调整（压测后调优）。

### 9. OTLP 接入

- 传输：OTLP/HTTP `POST /v1/traces`（`application/json` 与 `application/x-protobuf`）+ OTLP/gRPC `TraceService.export`（`PLUGENTO_TRACE_OTLP_GRPC_PORT`，默认 4317，`0` 关闭）。
- 鉴权：`PLUGENTO_TRACE_OTLP_API_KEY` 非空时要求 `Authorization: Bearer <key>` 或 `x-api-key: <key>`；不匹配返回 401 / `UNAUTHENTICATED`。生产环境**必须**配置该 key。
- 映射：span 的 traceId/spanId/parentSpanId/name/status/时间/属性 → `TraceRecorder.Span(type=OTLP_SPAN)`；支持 `gen_ai.tool.name`、`gen_ai.request.model`、`gen_ai.usage.input_tokens|prompt_tokens`、`gen_ai.usage.output_tokens|completion_tokens`；`plugento.workspace_id`（缺省 `PLUGENTO_TRACE_OTLP_WORKSPACE_ID`，默认 1）、`plugento.run_id`、`plugento.session_id` 用于归属关联。
- 生产部署已通过反向代理暴露 `/v1/traces`（HTTP）；gRPC 4317 需在防火墙/云安全组放行后才能公网直连（当前仅本机/内网验证）。
- 采样同样作用于 OTLP span（SUCCESS 健康 span 可被采样，FAILED 始终保留）。

### 10. 查询 API 与管理端 UI

- `GET /api/v1/admin/runs/{runId}/trace` → `RunTraceView{traceId, run, steps, events, auditLogs}`：
  - `steps` = `trace_spans` 按 `seq` 排序（无 Trace 数据时回退读取旧 `run_steps`）；
  - `events` = `trace_events` 时间线；
  - `auditLogs` = `audit_logs` 中 `target_type='run'` 且 `target_id=runId` 的 `run.start/run.confirm/run.cancel`。
- 管理端「运行记录」详情为 820px 抽屉，三个 Tabs：
  1. **步骤**：相对起点的横向瀑布图（按总耗时占比绘制）+ `Timeline` 时间线（类型、状态、耗时、模型/工具名、参数与响应摘要 JSON）；
  2. **事件**：`trace_events` 时间线（类型、名称、状态、payload 摘要）；
  3. **审计日志**：关联操作日志列表，可打开审计详情；审计详情抽屉中也可“查看运行追踪”互链。

### 11. 已验证项与当前限制

已由自动化测试与生产自测验证：
- `TraceIntegrationTest`（4 项）：OTLP JSON 入库、Protobuf 入库、采样（成功 span 丢弃/失败 span 保留）、保留清理；`TraceGrpcIntegrationTest`：gRPC 鉴权与入库；`ChatFlowIntegrationTest` 验证真实 Run 追踪异步落库。
- 生产 smoke（不含地址与密钥）：外部 `/v1/traces` JSON 上报采样行为、错误 key 401、Stream 消费组运行、管理端运行详情 Tabs 与瀑布图渲染、gRPC 端口监听。

当前限制（后续专题）：
- 采样率未接入管理端设置页；缺少丢弃/延迟指标面板。
- Trace UI 为步骤序列 + 瀑布图，未做多层 span 树（`parent_span_id` 已入库）。
- Redis pending 消息接管仅在 Worker 启动时执行一次，尚无周期 reaper；Redis 不可用时入队失败计入丢弃计数。
- 压测脚本、基线与 SLO 尚未落地（计划：平台压测隔离模型波动 + 端到端压测，覆盖 50/200/500/1000 活跃 Run 与持续运行）。
- 原始大字段仅摘要/截断，尚无对象存储引用（`object_key` 预留）。
