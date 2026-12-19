# ADR-0005 · Agent 运行追踪 MVP（MySQL + Redis Streams + OTLP）

- 状态：Accepted
- 日期：2026-12-19
- 相关：[operations/audit-and-tracing.md](../operations/audit-and-tracing.md)、[architecture/data-model.md](../architecture/data-model.md)

## 背景

原实现把步骤明细（`run_steps` 大 JSON）同步写入业务 MySQL，高并发下会拖慢 Run 主流程并放大业务库写入压力。用户要求把 Agent 运行追踪作为专题研究开源方案（Langfuse、Arize Phoenix、OpenTelemetry GenAI SemConv、Opik 等），并保证高并发下的效率与速度，后续要做压测。

## 决策

1. **业务状态与轨迹分析拆分**：`runs`、`usage_records`、`audit_logs` 保留在业务 MySQL 同步强一致；轨迹写独立 `trace_runs` / `trace_spans` / `trace_events`（迁移 `V20261219200000__trace_store.sql`），由 `TraceJdbc` 独立 Hikari 连接池访问（默认同库，可配 `PLUGENTO_TRACE_DB_URL` 指到独立库/Schema）。
2. **热路径只入队**：`TraceRecorder` 轻量组装 + 入队，队列满时计数丢弃不阻塞主流程；`ChatService`/`ToolGatewayImpl` 不再同步写 `run_steps`，改发 span（LLM_CALL、TOOL_CALL）与事件（run.started、confirmation.required、confirmation.decided、run.finished）。
3. **队列选 Redis Streams**：配置 `PLUGENTO_TRACE_REDIS_URL` 时使用 `RedisStreamTraceTransport`（XADD、Consumer Group、启动时 `XAUTOCLAIM` 接管 pending、XACK、近似 XTRIM）；未配置时退回有界内存队列（测试/本地）。
4. **批量落库**：`TraceWorker` 虚拟线程后台消费，默认 200 条 / 200ms；`TraceStoreWriter` 以 `INSERT IGNORE` 幂等写 span/event、UPSERT `trace_runs`，分片 ≤1000。
5. **存储先用 MySQL**：不直接内嵌 Langfuse/Opik 全栈；大字段以摘要/截断为主，预留后续对象存储或 ClickHouse 替换空间。
6. **分级保留 7 / 30 / 90 天**：`TraceRetentionService` + 每 30 分钟调度——7 天清 `trace_events` 与 span 摘要列，30 天删 `trace_spans`，90 天删 `trace_runs`。
7. **对外 OTLP**：优先 OTLP/HTTP `POST /v1/traces`（JSON），兼容 OpenTelemetry GenAI 语义约定，可用于外部 Agent 上报或导出到 Langfuse/Phoenix/Jaeger/Tempo；用 API Key 鉴权。
8. **查询兼容**：管理端步骤接口优先读 `trace_spans`，无 Trace 数据回退旧 `run_steps`。

## 后果

- 正面：Run 主流程不再承担每步大 JSON 写入；多实例可通过 Redis Streams 共享消费；可观测数据可对接标准 OTLP 生态。
- 代价：Trace 数据为异步最终一致（管理端详情可能短暂延迟出现）；多一套连接池与清理调度；旧 `run_steps` 表保留用于兼容。
- 约束：Redis 不可用时入队失败只计数不阻塞业务；Trace 库若独立部署需先执行 trace 表迁移。

## 备选方案与否决原因

- Kafka：MVP 规模过重，保留为未来可选替换（`TraceTransport` 可扩展）。
- ClickHouse / 对象存储直上：运维成本高，待规模与压测数据证明需要后再演进。
- 同步写业务库：正是要解决的问题，否决。

## 参考

- `.agent/topics/agent-run-tracing.md`（调研、架构图、压测口径）
- 提交 `887f5444`、`c5d1c27f`、`3f0a93fb`
- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/trace/`
