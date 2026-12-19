# 专题：Agent 运行追踪（Run Tracing）

> 状态：待专题讨论（2026-12-19 登记）
> 相关：管理员操作审计见 `audit_logs` / `.agent/notes/plugento-architecture.md`；本专题只讨论 Agent 执行过程的可观测、可追踪与可回放。

## 1. 为什么单独立题

管理员操作审计（`audit_logs`）回答的是「谁在什么时候通过接口改了什么」；
Agent 运行追踪回答的是「一次 Run 里模型、工具、确认、上下文、产物分别发生了什么」。
两者服务对象、数据量级、保留策略和隐私边界都不同，需要单独定目标和模型，不混在 `audit_logs` 里。

## 2. 当前已有的基础

- `runs`：一次 Run 的状态、`agent_profile_id`、`skill_key`、prompt/completion tokens、错误码/错误信息、开始/结束时间。
- `run_steps`：按 `seq` 记录步骤，当前有 `LLM_CALL`、`TOOL_CALL`，含 `request_json`、`response_json`、`status`、`error_message`、`started_at`、`finished_at`。
- `usage_records`：模型调用、prompt/completion tokens、耗时。
- SSE 事件流：`run.started` / `message.delta` / `message.done` / `tool.started` / `tool.finished` / `confirmation.required` / `artifact.created` / `run.finished`。
- `audit_logs`：`run.start` / `run.confirm` / `run.cancel` 等 HTTP 入口操作。
- 管理端「运行记录 → 详情」：已能看 Run 基础信息和 `run_steps` 简单时间线。
- `TelemetryExporter` 槽位：当前默认实现只打结构化日志 + 内存计数，未持久化。

### 已知缺口

- 没有统一的 `trace_id` / `span_id` / `parent_span_id`、步骤树和跨组件关联 ID。
- 步骤类型不完整：缺少确认等待/决定、用户输入、上下文组装、技能命中、产物生成、Harness 事件、外部 ACP 进程事件、错误堆栈、重试记录等。
- 没有步骤级耗时统计与成本拆分，也没有按 Agent / 工具 / 模型的聚合视图。
- 大字段（prompt、工具参数、响应）未定义脱敏、截断、归档与保留策略。
- 外部 Harness（ACP）与插件 stdout/stderr 日志尚未与 Run 关联。
- 运行轨迹与管理员审计之间缺少关联（例如从一次 Run 跳到对应操作日志）。
- 事件流（SSE）与持久化步骤可能不一致：实时推送成功但落库失败时难以排查。

## 3. 专题讨论清单

### 3.1 产品目标与使用场景
- 主要使用者是谁：业务用户排障、管理员审计、开发者调试、运营看成本、售前演示？
- 最核心的三个场景是什么？（例如：一次对账为什么失败；哪个工具/模型最慢最贵；某次文件写入谁确认的）
- 是否需要「重放」或「导出报告」？

### 3.2 数据模型
- 是否引入 `trace_id`（一次 Run 或一次用户请求）与 `span_id` / `parent_span_id`？
- 步骤类型枚举与字段：`CONTEXT_BUILD`、`SKILL_SELECTED`、`LLM_CALL`、`TOOL_CALL`、`TOOL_CONFIRMATION_REQUESTED`、`TOOL_CONFIRMATION_DECIDED`、`ARTIFACT_CREATED`、`HARNESS_EVENT`、`RETRY`、`ERROR` 等。
- 每个步骤需要哪些字段：名称、类型、状态、输入摘要、输出摘要、耗时、token、cost、错误、关联对象 ID（工具名、模型、文件、确认人、插件 id）。
- 大字段存储：步骤摘要 vs 明细分表/对象存储？是否保留完整 prompt/response？

### 3.3 采集边界与埋点位置
- 内核埋点：ChatService、ContextBuilder、Harness、ToolGateway、ConfirmationGate、ArtifactCollector、ModelGateway。
- 插件/Harness 侧：MCP 工具调用、插件 stderr、ACP 外部 agent 事件如何上报并关联到 run/step？
- 渠道/触发器发起时如何传递 trace 上下文（后续多渠道、定时任务）？

### 3.4 隐私、安全与治理
- 敏感信息脱敏（密码、密钥、个人数据、文件内容）与可配置脱敏策略。
- 保留周期、归档/清理任务、单工作区隔离、管理员与普通成员可见范围。
- 与 `audit_logs` 的职责边界与互相跳转关联方式。

### 3.5 存储与工程实现
- 继续 MySQL 表还是引入 OpenTelemetry / 专门 trace 存储？MVP 最小方案？
- 同步写 vs 异步队列（event_outbox 已存在）保证 SSE 与落库一致性。
- 写放大与查询性能：索引设计、分页/游标、大列表过滤。
- 失败降级：追踪写入失败不能影响主流程。

### 3.6 UI 与交互
- 管理端运行记录页：列表筛选（Agent、状态、时间、模型、工具、耗时）、运行详情时间线/步骤树、步骤展开查看输入输出。
- 工作台是否展示面向用户的简化执行过程（与管理员视图分级）。
- 运行与操作日志互链、导出/分享。

### 3.7 验收与迭代拆分
- 讨论后补：MVP 范围、数据迁移、接口契约、测试方案（含现有 `run_steps` 兼容）。

## 4. 当前代码入口（讨论时参考）

- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/application/ChatService.java`
- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/tool/ToolGatewayImpl.java`
- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/tool/ConfirmationGate.java`
- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/event/RunEventHub.java`
- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/application/ArtifactCollector.java`
- `backend/plugento-kernel-api/src/main/java/io/github/xiaou61/plugento/kernel/api/telemetry/TelemetryExporter.java`
- 管理端运行详情：`frontend/apps/admin/src/App.tsx`（运行记录 tab + 详情 Drawer）
