# ADR-0006 · OTLP Protobuf/gRPC、采样与 Trace 详情 UI

- 状态：Accepted
- 日期：2026-12-19
- 相关：[operations/audit-and-tracing.md](../operations/audit-and-tracing.md)、[api/api.md](../api/api.md)

## 背景

在追踪 MVP（ADR-0005）之后，用户要求继续补齐：OTLP Protobuf 与 gRPC 接入、启用采样、以及管理端可查看 Run 追踪详情。同时需要让运行记录与操作日志可互相追溯。

## 决策

1. **OTLP/HTTP 双内容类型**：`POST /v1/traces` 同时支持 `application/json` 与 `application/x-protobuf`，共用 `TraceOtlpIngestor` 映射逻辑；鉴权支持 `Authorization: Bearer <key>` 或 `x-api-key`（`PLUGENTO_TRACE_OTLP_API_KEY`）。
2. **OTLP/gRPC**：`TraceService.export` 监听 `PLUGENTO_TRACE_OTLP_GRPC_PORT`（默认 4317，`0` 关闭），使用官方 OpenTelemetry Proto（`opentelemetry-proto 1.12.0-alpha`、`grpc 1.86.0`、`protobuf-java 4.36.2`，版本在根 `pom.xml` properties 统一）。
3. **属性映射**：`gen_ai.tool.name`、`gen_ai.request.model`、`gen_ai.usage.input_tokens|prompt_tokens`、`gen_ai.usage.output_tokens|completion_tokens`；`plugento.workspace_id`、`plugento.run_id`、`plugento.session_id` 用于归属。
4. **采样**：启用 `PLUGENTO_TRACE_SAMPLING_ENABLED`（默认 true），`PLUGENTO_TRACE_SAMPLING_RATE` 默认 `0.2`；按 `trace_id` 哈希确定性 Head 采样；Run 摘要、`run.*`/`confirmation.*`/`error` 事件与非 `SUCCESS` span 始终保留；`sampledOutCount()` 计数。
5. **深度查询 API**：`GET /api/v1/admin/runs/{runId}/trace` 返回 `traceId/run/steps/events/auditLogs`。
6. **Trace 详情 UI**：运行详情升级为 820px 抽屉 + 三 Tabs：步骤（瀑布图 + Timeline，参数/响应 JSON 格式化）、事件（`trace_events` 时间线）、审计日志（关联 `run.start/confirm/cancel`）。审计详情抽屉可“查看运行追踪”，运行详情审计 Tab 也可反跳审计详情；`run.start` 通过请求属性补齐 `targetId=runId`。
7. **生产暴露**：nginx 增加 `/v1/traces` 反代；gRPC 4317 监听，但公网直连需防火墙/云安全组放行。

## 后果

- 正面：兼容标准 OTLP 采集器与 SDK；采样显著降低健康运行写入量同时不丢失败线索；运行详情具备排障所需的步骤/事件/审计三视角。
- 代价：引入 gRPC/Protobuf 运行依赖并需固定版本；OTLP HTTP 与 gRPC 端口需分别暴露与保护；采样率暂只能通过环境变量调整。
- 约束：生产必须配置 OTLP API Key；采样默认丢弃部分成功 span，调试单次问题时可临时将采样率调为 1.0。

## 备选方案与否决原因

- 仅支持 OTLP/JSON：不支持原生 gRPC/Protobuf 客户端，用户要求补齐，否决。
- 对所有 span 全量保留：写入成本高，采用分级采样 + 错误必留。

## 参考

- 提交 `90589d9c`
- `TraceIntegrationTest`、`TraceGrpcIntegrationTest`
- `backend/plugento-web/src/main/java/io/github/xiaou61/plugento/web/` 中 OTLP 控制器/gRPC 服务
