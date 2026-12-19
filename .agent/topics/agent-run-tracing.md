# 专题：Agent 运行追踪（Run Tracing）

> 状态：调研、方案拍板与 MVP 实现已落地（2026-12-19），并已补齐 OTLP Protobuf/gRPC、采样与 Trace UI/审计互链；后续进入压测与成本/树形展示深化
> 相关：管理员操作审计见 `audit_logs` / `.agent/notes/plugento-architecture.md`；本专题讨论 Agent 执行过程的可观测、可追踪、高并发与可回放。

## 0. 结构图与业务流程图

### 0.1 技术架构图（MVP：MySQL + Redis + OTLP）

![Agent 运行追踪技术架构](agent-run-tracing-architecture.svg)

### 0.2 业务流程图与数据流

![Agent 运行追踪业务流程与数据流](agent-run-tracing-business-flow.svg)

## 1. 为什么单独立题

管理员操作审计（`audit_logs`）回答的是「谁在什么时候通过接口改了什么」；
Agent 运行追踪回答的是「一次 Run 里模型、工具、确认、上下文、产物分别发生了什么」。
两者服务对象、数据量级、保留策略和隐私边界都不同：

- **审计**：低频、强一致、不可采样、长期保留；
- **运行追踪**：高频、每步多事件、可采样、可降级、可归档、可清理。

因此不混在 `audit_logs` 里，也不共用同一条写入管线。

## 2. 当前已有的基础

- `runs`：一次 Run 的状态、`agent_profile_id`、`skill_key`、prompt/completion tokens、错误码/错误信息、开始/结束时间。
- `run_steps`：按 `seq` 记录步骤，当前有 `LLM_CALL`、`TOOL_CALL`，含 `request_json`、`response_json`、`status`、`error_message`、`started_at`、`finished_at`。
- `usage_records`：模型调用、prompt/completion tokens、耗时。
- SSE 事件流：`run.started` / `message.delta` / `message.done` / `tool.started` / `tool.finished` / `confirmation.required` / `artifact.created` / `run.finished`。
- `audit_logs`：`run.start` / `run.confirm` / `run.cancel` 等 HTTP 入口操作；`audit_logs.changes_json` 可记录操作级 before/after。
- 管理端「运行记录 → 详情」：Run 基础信息 + `run_steps` 简单时间线。
- `TelemetryExporter` 槽位：当前默认实现只打结构化日志 + 内存计数，未持久化。

### 现状风险（高并发视角）

1. `ChatService` / `ToolGatewayImpl` 每一步同步 `insert / finish run_steps`，且 `request_json/response_json` 存完整 prompt/消息/工具参数与响应 → 大字段写放大、MySQL binlog/IOPS/连接池压力。
2. 同一 `runs` 行在一次运行中被多次更新（状态切换、结束），高并发下产生行锁/热点写。
3. `usage_records` 同步插入；trace 与业务表共用一个 MySQL。
4. 没有任何步骤事件是异步或批量的，模型/工具主流程会被存储抖动拖慢。
5. 没有 `trace_id / span_id / parent_span_id`、步骤类型不完整、没有统一 trace 上下文可跨 Harness/插件/外部 ACP 传递。
6. 没有采样、分级保留、TTL/归档；大字段没有引用化。
7. SSE 事件中心与运行状态只在单进程内存，多实例部署时缺少共享/回放策略。

## 3. 开源项目调研

| 项目 | 定位 | 架构与方法 | 可借鉴点 |
|---|---|---|---|
| **Langfuse** | 开源 LLM/Agent 可观测平台（核心自部署，部分企业功能需 license） | Web + Worker 双容器；Postgres 存事务数据，ClickHouse 存 traces/observations/scores，Redis/Valkey 做缓存与队列，S3 存事件与多模态附件 | **入站批量写 S3 → Redis 只存队列引用 → Worker 从 S3 取数异步写 ClickHouse**；API Key/Prompt 缓存；ClickHouse 宽表尽量不可变、避免读时 join/去重；所有事件先落对象存储保证 DB 暂时不可用时仍可恢复；官方称月处理 110B+ observations |
| **Opik（Comet，Apache-2.0）** | LLM/Agent tracing + 评估 | Java 25/Dropwizard 后端 + Python 评估服务 + React 前端；MySQL 事务数据，ClickHouse traces/spans/experiments/scores（R2DBC 响应式 + async inserts），Redis 缓存/限流/锁/Streams，MinIO 附件 | SDK 端**异步批量上报**（Python 内存上限 50MB 批量队列 + 指数退避；TS 300ms/100 条防抖）；后端内存 AsyncEventBus + 虚拟线程，跨实例异步流程用 Redis Streams consumer group；MySQL 与 ClickHouse 按数据性质拆分 |
| **Arize Phoenix** | 开源 LLM/Agent 调试、评估与 tracing | 单 Phoenix 服务；OTLP HTTP `/v1/traces` 或 gRPC 4317；SQLite（开发）/PostgreSQL（生产）；多实例共享同一 DB；更高吞吐导向商业 Arize AX OLAP | **OTLP 原生 + OpenInference 语义约定**；接收 spans 先入内存队列，再**批量写数据库**；定位偏调试/评估，单租户，Postgres 有规模上限 |
| **OpenTelemetry GenAI SemConv / OpenInference** | 厂商中立的语义标准与采集层 | OTLP spans/metrics/events；Collector receivers → processors → exporters；GenAI 约定独立在 `semantic-conventions-genai` 仓库，覆盖模型调用、Agent、MCP、工具、usage、异常 | 统一 `trace_id/span_id/parent_span_id` 与 `gen_ai.*` 属性；内部自研存储也可天然兼容 OTLP，后续随时导出到 Langfuse/Phoenix/Opik/Jaeger |
| **LangGraph Persistence** | Agent 图状态持久化 | Checkpointer 存线程级状态快照（PostgresSaver/SqliteSaver，每个 super-step checkpoint）；Store 存跨线程长期记忆 | **状态快照**用于继续对话、human-in-the-loop、time travel、故障恢复；官方提醒 checkpoint 会无限增长，需要保留/清理策略 |
| **Temporal** | 开源 durable execution / 持久化工作流 | Workflow 事件历史持久化；Worker 崩溃可恢复；Activity 支持重试、超时、heartbeat | 把 Agent 循环建模为 Workflow，模型/工具调用为 Activity；崩溃后恢复而不是重跑；人工审批用 Signal/Update + durable Timer；任务队列优先级/公平性；Continue-As-New 控制历史长度 |
| **OTel Collector + ClickHouse / Jaeger / Tempo** | 通用追踪基础设施 | Collector 管线（memory_limiter / batch / attributes / sampling / exporters，可经 Kafka）；ClickHouse 适合高写入分析；Jaeger/Tempo 做分布式追踪 | Head sampling 低开销按 trace_id 比例；Tail sampling 看完整 trace 后保留错误/慢请求；ClickHouse 生产推荐 `async_insert=1, wait_for_async_insert=1`，服务端缓冲批量落盘，避免小批量同步写产生 “too many parts” |

参考来源：

- [Langfuse Self-hosting Architecture](https://langfuse.com/self-hosting)
- [Opik Platform Architecture](https://www.comet.com/docs/opik/self-host/architecture)
- [Arize Phoenix Architecture](https://arize.com/docs/phoenix/self-hosting/architecture)
- [OpenTelemetry GenAI Semantic Conventions](https://github.com/open-telemetry/semantic-conventions-genai)
- [OpenInference](https://github.com/Arize-ai/openinference)
- [LangGraph Persistence](https://docs.langchain.com/oss/python/langgraph/persistence)
- [Temporal Design Patterns / AI agents](https://docs.temporal.io/evaluate/use-cases-design-patterns)
- [OpenTelemetry Sampling](https://opentelemetry.io/docs/concepts/sampling/)
- [OpenTelemetry Collector Configuration](https://opentelemetry.io/docs/collector/configuration/)
- [ClickHouse Asynchronous Inserts](https://clickhouse.com/docs/optimize/asynchronous-inserts)

### 从中提炼的架构思想

1. **业务事务与轨迹分析分库**：Postgres/MySQL 放配置、权限、Run 摘要；ClickHouse（或专用 trace 存储）放高写入 trace；不要用同一个 MySQL 扛所有每步明细。
2. **入站先缓冲、异步批量落库**：Langfuse 的 S3 staging + Redis 队列 + Worker，Opik/Phoenix 的队列/批量写，ClickHouse async insert 都是同一思路——主流程只负责快速接收，存储由后台批量消化。
3. **大字段对象存储化**：prompt、工具大响应、附件、截图进 S3/MinIO/本地对象文件，trace 行只存引用、hash、摘要和大小。
4. **标准化优先**：采用 OpenTelemetry GenAI 语义模型，内部可以自研轻量存储，同时保留 OTLP 导出能力，不被某个平台锁死。
5. **「恢复执行的状态」与「观察过程的轨迹」要分开**：LangGraph/Temporal 偏恢复（快照/事件历史/幂等/重放），Langfuse/Phoenix/Opik 偏观测（完整 trace/输入输出/成本/评估）。
6. **采样分层**：Head 采样便宜、Tail 采样按错误/延迟筛选；健康流量可采样，错误和慢请求必须全留。
7. **有界队列 + 背压 + 降级**：过载时允许丢弃可采样的明细，但不能阻塞 Agent 主流程，也不能丢 Run 状态/错误/人工确认/Token 汇总。

## 4. 高并发下保障效率与速度的设计

### 4.1 热路径原则

Harness 主循环只做内存操作：

- 更新内存 `RunState`（状态、步骤 seq、Token 计数）
- 向当前进程事件总线发轻量事件（供 SSE）
- 将步骤事件放入**有界内存队列**

后台独立 I/O 线程/虚拟线程消费队列，批量写存储。

禁止事项：

- 每收到一个 token delta 写一次数据库；
- 每次工具调用同步 insert `run_steps` 并等待 MySQL；
- 持有数据库事务/连接等待 LLM 或插件响应；
- 把完整 messages 历史复制到每个 step 的 `request_json`（平方级存储放大）。

### 4.2 存储分层（演进目标；MVP 先按第 7 节使用 MySQL）

```
业务 MySQL（事务、状态机、配置、权限、审计、Run 摘要/Checkpoint）
        │
        └── 异步 trace 管道（有界队列 → Redis Streams）
                 ├── 热缓存：Redis（短保留、队列 / 续传辅助）
                 ├── 轨迹明细：MVP = MySQL 独立追踪库/数据源（后续可平滑替换 ClickHouse）
                 └── 大字段 / 附件：摘要/截断为主；后续可选本地对象目录 / S3 / MinIO（trace 只存引用）
```

- 业务 MySQL：只保留事务一致性和低频摘要（`runs`、`run_checkpoints`、`usage_records`、`audit_logs`）。
- **MVP 追踪存储（已拍板）**：MySQL 独立数据源 / 独立库或 Schema 的 `trace_spans`、`trace_events`，异步批量写；保持 TraceStore 接口，规模上来后可平滑切 ClickHouse。
- 大字段：默认摘要 + 截断；后续对象存储存完整 prompt / 工具大响应 / 附件，trace 行存 `object_key / hash / size / 摘要`。

### 4.3 队列、批量与背压（已拍板 Redis Streams）

- 队列：进程内有界缓冲 → **Redis Streams + Consumer Group**（多实例共享，`XAUTOCLAIM` 接管 pending 消息，`maxlen` 近似裁剪）；Kafka 仅作为未来更大规模的可选替换。
- 批量：按条数（100~500）或时间（100~500ms）任一触发 flush；MySQL 批量 INSERT 分片 ≤1000 条；ClickHouse 作为后续替换时使用 async inserts + `wait_for_async_insert=1`。
- 过载背压优先级：
  1. Run 状态 / 错误 / 人工确认 / Token 汇总：绝不丢；
  2. 普通健康 Run 的大明细：可采样或丢弃，并记录丢弃计数与指标；
  3. 永不阻塞主流程或无限堆积内存。
- 事件带 `event_id + run_id + seq`，写入幂等/可去重，重试安全。

### 4.4 采样与分级保留（已拍板 7 / 30 / 90 天）

采样优先级（保留期内）：
- 始终生成：Run 状态、起止时间、模型/token 汇总、错误、耗时、工具调用名称、人工确认结果；
- 重点保留明细：失败 Run、超时、慢请求（p99 以上）、人工确认/拒绝、指定租户/Agent；
- 健康流量明细：Head 按比例采样（高负载可降到 1%~10%）+ Tail 按错误/延迟筛选；按工作区/Agent 可配置（默认采样率待压测后确定）。

保留周期（已拍板默认）：
- 原始明细 / 原始事件（payload）：**7 天**；
- 步骤摘要 / span：**30 天**；
- Run 汇总 / 聚合统计（追踪库内）：**90 天**；
- 目前没有“必须无限期 100% 保留”的 trace 对象；`audit_logs` 审计保留策略另行定义，不在本专题内。

### 4.5 Java 并发与 SSE

- 模型/工具阻塞 I/O 用虚拟线程 + 有界信号量控制并发与供应商限流；避免无界线程/任务。
- 每个 Run 内单写者顺序执行，`seq` 内存递增；不要每步 `SELECT MAX(seq)`，不要全局锁。
- 独立连接池/数据源：业务查询、审计写入、trace 写入隔离，避免 trace 慢查询拖垮登录/会话接口。
- SSE：按 `runId` 分区，订阅者各有有界缓冲；慢消费者断开/丢弃不阻塞发布者；事件带 `seq`，断线重连从持久化/缓存回放；大内容只推摘要，详情按需拉取。
- 指标：队列长度、flush 耗时、丢弃数、写入滞后、DB/ClickHouse 延迟、SSE 投递延迟。

### 4.6 审计与追踪分离

- `audit_logs` 低频、不可采样、不可丢，独立事务写入；
- trace 高频、可采样、可降级、可归档清理；
- 两套存储/队列/写入器，通过 `run_id / session_id` 关联互链但不共享写入管线。

## 5. 针对 Plugento 的分阶段演进路线（按已拍板方案）

### 阶段 1（MVP）：MySQL 减负 + Redis Streams 异步化 + OTLP
- 热路径只写内存 `RunState` + `RunEventHub` + 有界队列，后台异步批量落库；
- `Run 状态/Checkpoint/usage 汇总/审计` 走业务 MySQL（同步强一致）；`轨迹步骤/事件` 拆成独立模型走 MySQL 追踪库（异步批量，独立数据源/连接池）；
- `run_steps` 大 JSON 改摘要 + 大字段截断/引用；Token 聚合只在 Run 结束写一次；
- 引入 `trace_id / span_id / parent_span_id / seq`、耗时、扩展步骤类型；
- 保留清理调度：原始明细 7 天 → 步骤摘要 30 天 → Run 汇总 90 天；
- 暴露 OTLP 端点（`/v1/traces` HTTP，可选 gRPC），对外兼容并可导出 Langfuse/Phoenix/Jaeger/Tempo；
- 增加写入指标（队列长度、flush 耗时、丢弃数、写入滞后）并兼容现有管理端时间线。

### 阶段 2（规模上来后）：存储替换与增强
- 把 trace 存储从 MySQL 追踪库按 TraceStore 接口平滑替换为 ClickHouse（按天分区 + TTL），业务不改；
- 大字段切对象存储（本地目录 / S3 / MinIO）；
- 多实例继续用 Redis Streams Consumer Group（必要时再评估 Kafka）；
- OTLP 导出/Collector 按需开启，内部 UI 仍读自有 trace store。

### 阶段 3：采样、成本与体验
- 全量摘要 + 分级采样明细（默认采样率压测后调优）；保留清理任务；
- 步骤树/瀑布图、失败重放、Token/成本拆分、按 Agent/工具聚合；
- 审计与追踪互链（Run ↔ 操作日志）。

## 6. 压测方案与验收口径（后续实施）

### 6.1 平台压测（隔离模型波动）
- 用 `ScriptedModelProvider` / fake provider 模拟固定延迟与 token 流（100ms / 500ms / 2s），工具用 stub；
- 并发 50 / 200 / 500 / 1000 活跃 Run 逐步 ramp-up，再测 spike 与 30~60 分钟 soak；
- 采集：Run 启动延迟、首 token 延迟、端到端 p50/p95/p99、每秒步骤数、队列长度/写入滞后、丢弃事件数、DB/ClickHouse 写入延迟、连接池等待、CPU/内存/GC/虚拟线程数、SSE 投递延迟、错误率。

### 6.2 端到端压测
- 接真实模型（或本地 mock LLM）测真实链路，重点看平台额外开销（trace 写入、序列化、SSE）占比。

### 6.3 验收目标（示例，可调）
- 追踪写入额外延迟：p99 < 5ms/步 或 < 1~2% 端到端耗时；
- 压测过程中 Run 状态/汇总零丢失、零错乱；队列积压可恢复；
- 过载降级：状态/错误/人工确认/汇总必须保留，仅可采样丢弃普通健康 trace 明细并报警；
- trace 写入不打满业务连接池，不拖慢登录/会话接口；
- 重启/多实例下 SSE 按 `seq` 断线续传，不重不漏。

## 7. 已拍板决策（2026-12-19）

| # | 议题 | 拍板结论 |
|---|---|---|
| 1 | MVP 存储选型 | **暂时只用 MySQL**：业务库与追踪库拆独立数据源/库或 Schema，异步批量写；不引入 ClickHouse，保留 TraceStore 接口以便后续平滑替换 |
| 2 | 保留周期与必须保留对象 | **默认 7 / 30 / 90 天分级保留**：原始明细 7 天 → 步骤摘要 30 天 → Run 汇总 90 天；**目前没有必须长期 100% 保留的 trace 对象**；默认采样率待压测后调优（接口可配置） |
| 3 | OTLP 端点 | **对外提供 OTLP 端点**：优先 OTLP/HTTP `/v1/traces`（可选 OTLP/gRPC），使用 OpenTelemetry GenAI 语义约定；可用于外部 Agent 上报，也可按需导出 Langfuse / Phoenix / Jaeger / Tempo |
| 4 | 多实例队列 | **选 Redis**：Redis Streams + Consumer Group（`XAUTOCLAIM` 处理 pending、`maxlen` 裁剪）；Kafka 仅未来可选 |
| 5 | Checkpoint 与 Trace 关系 | **拆成两条模型 / 两条写入路径**：`runs` / `run_checkpoints` / `usage_records` / `audit_logs` 走业务 MySQL 同步强一致；`trace_spans` / `trace_events` 走追踪库异步批量写 |
| 6 | 压测基线与 SLO | **暂不设定**：压测场景、并发目标和 SLO 数值后续在压测专题/实施前单独拍板 |

### 7.1 MVP 落地规格（依据以上决策）

- **热路径**：`RunState` 内存状态 + `RunEventHub` SSE 广播 + 有界内存缓冲；每步事件只入队，不等待落库。
- **队列**：Redis Streams `XADD`；Trace Writer Worker 以 Consumer Group 消费，批量 100~500 条或 100~500ms flush，MySQL 批量 INSERT 分片 ≤1000 条，`event_id + run_id + seq` 幂等去重。
- **MySQL 业务库**：`runs`（状态/模型/Token 汇总）、`run_checkpoints`（恢复用状态快照）、`usage_records`、`audit_logs`；低频状态切换同步写，事务短，独立连接池。
- **MySQL 追踪库（独立数据源/库或 Schema）**：`trace_spans`、`trace_events`（`trace_id / span_id / parent_span_id / seq / type / status / duration_ms / attributes 摘要 / object_key`）；索引：`(run_id, seq)`、`(created_at)`、`(span_id)`；定时清理 7/30/90 天分层。
- **大字段**：MVP 以摘要/截断为主，预留 `object_key` 引用；后续需要时再启用本地对象目录 / S3 / MinIO。
- **OTLP 端点**：对外暴露 OTLP/HTTP `/v1/traces`（可选 gRPC 4317），鉴权 + 限流，转换到内部 Trace 模型；可选 OTel Collector 导出到外部平台。
- **审计边界**：`audit_logs` 保持同步、强一致、不采样；与 trace 通过 `run_id / session_id` 关联互链。
- **不直接内嵌 Langfuse/Opik 全栈**：借鉴其架构思想（入站缓冲、队列、批量、摘要/引用、采样），自身通过 `TelemetryExporter` / TraceStore 接口保持可插拔。

### 7.2 待后续确定

- 默认采样率（压测后确定，先全量摘要 + 可配置采样）；
- 压测基线场景、并发目标与 SLO 数值（后续压测前单独拍板）。

## 8. 当前代码入口（实施时参考）

- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/application/ChatService.java`
- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/tool/ToolGatewayImpl.java`
- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/tool/ConfirmationGate.java`
- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/event/RunEventHub.java`
- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/application/ArtifactCollector.java`
- `backend/plugento-kernel-api/src/main/java/io/github/xiaou61/plugento/kernel/api/telemetry/TelemetryExporter.java`
- 管理端运行详情：`frontend/apps/admin/src/App.tsx`（运行记录 tab + 详情 Drawer）

## 9. 实现进度（2026-12-19 MVP 已落地）

### 已完成
- **Trace 存储表（MySQL）**：迁移 `V20261219200000__trace_store.sql` 新增 `trace_runs`、`trace_spans`、`trace_events`；`TraceJdbc` 使用独立 Hikari 连接池/数据源（默认同库，可用 `PLUGENTO_TRACE_DB_URL` 指向独立库/Schema）。
- **异步管道**：
  - `TraceRecorderImpl` 只做轻量 JSON 组装 + 入队，有界队列满时计数丢弃不阻塞主流程；
  - `TraceTransport`：配置 `PLUGENTO_TRACE_REDIS_URL` 时使用 `RedisStreamTraceTransport`（XADD / Consumer Group / XAUTOCLAIM / XACK + 近似裁剪），未配置时使用有界内存队列（测试/本地）；
  - `TraceWorker` 后台虚拟线程批量消费（默认 200 条 / 200ms 轮询），`TraceStoreWriter` 批量 `INSERT IGNORE` / UPSERT 写 MySQL（分片原则保持 ≤1000，单批默认 200）。
- **热路径接入**：`ChatService` / `ToolGatewayImpl` 不再同步写 `run_steps`，改为 `TraceRecorder` 上报 LLM_CALL / TOOL_CALL span 与 run.started / confirmation.required / confirmation.decided / run.finished 事件；seq 在内存递增，确认 stepId 使用 seq。
- **状态与 Trace 拆分**：`runs` / `usage_records` / `audit_logs` 留在业务 MySQL 同步强一致；Run 状态/Token 汇总写 `trace_runs`，步骤明细写 `trace_spans` / `trace_events`。
- **查询兼容**：管理端 `/api/v1/admin/runs/{runId}/steps` 优先读取 `trace_spans`（按 seq 排序），无 Trace 数据时回退历史 `run_steps`。
- **保留清理**：`TraceRetentionService` + `TraceRetentionScheduler` 默认每 30 分钟执行：7 天清空 span 原始摘要与 `trace_events`，30 天删除 `trace_spans`，90 天删除 `trace_runs`。
- **OTLP 端点（JSON + Protobuf + gRPC）**：`POST /v1/traces` 同时支持 `application/json` 与 `application/x-protobuf`（OTLP/HTTP），并通过 nginx 对外暴露；gRPC `TraceService` 监听 `PLUGENTO_TRACE_OTLP_GRPC_PORT`（默认 4317，0 关闭），支持 `Authorization: Bearer <key>` 或 `x-api-key`（`PLUGENTO_TRACE_OTLP_API_KEY`）；映射 `gen_ai.*` 工具/模型/token 属性与 `plugento.workspace_id` / `plugento.run_id` 等关联属性。
- **采样（已启用）**：`plugento.trace.sampling-enabled=true`，`sampling-rate` 默认 0.2（可用 `PLUGENTO_TRACE_SAMPLING_RATE` 调整）；Run 摘要、关键事件（run.* / confirmation.* / error）与非 SUCCESS span 始终保留，健康成功 span 按 `trace_id` 哈希确定性 Head 采样；每次采样丢弃计数可在 `TraceRecorderImpl.sampledOutCount()` 查看。
- **Trace 深度查询与 UI**：新增 `GET /api/v1/admin/runs/{runId}/trace` 返回 `traceId / run / steps / events / auditLogs`；管理端运行详情升级为 820px 抽屉 + Tabs：
  - 步骤：相对耗时瀑布图 + 原时间线（步骤 input/output 格式化 JSON）
  - 事件：`trace_events` 时间线（run.started / confirmation.* / run.finished 等）
  - 审计日志：按 Run 关联的 `run.start / run.confirm / run.cancel` 操作日志，可跳到审计详情；审计详情抽屉也可「查看运行追踪」互链（`run.start` 通过请求属性补齐 runId）
- **生产验证**：已部署 quick-server 并接入本机 Valkey/Redis（DB 1），`plugento:trace:events` Stream + 消费组工作正常；OTLP JSON / Protobuf / gRPC(4317) 上报、采样（0.2 下健康 span 被丢弃、错误 span 保留）、真实 Run 追踪与管理端运行详情（瀑布/事件/审计 Tabs）均已验证。

### 当前限制 / 后续
- 默认采样率 0.2 目前仅由环境变量配置，未在管理端提供可视化配置；压测后可按结果调优。
- Trace UI 采用步骤序列 + 瀑布图，尚未做多层嵌套 span 树；OTLP 外部多 span 的父子关系已入库（`parent_span_id`），后续可做树形展示。
- Redis Stream 的 pending 接管目前只在 Worker 启动时执行一次，后续可加周期 reaper；Redis 不可用时入队失败计入丢弃计数（不阻塞主流程）。
- gRPC 端口 4317 需在服务器防火墙/云安全组放行后才能从公网直连；HTTP `/v1/traces` 已通过 8041 nginx 对外提供。
- 压测脚本、基线与 SLO 尚未设定。
