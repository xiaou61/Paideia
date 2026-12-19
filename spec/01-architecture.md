# 01 · 总体架构

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19

## 1. 架构图

### 1.1 总体架构图

![Plugento 整体架构](diagrams/plugento-architecture.svg)

### 1.2 业务架构图

![Plugento 业务架构](diagrams/plugento-business-architecture.svg)

> 运行追踪专题架构与业务流程图见 [07-audit-and-tracing.md](07-audit-and-tracing.md) 与 `diagrams/agent-run-tracing-*.svg`。

## 2. 后端 11 个 Maven 模块

坐标 `groupId=io.github.xiaou61`，基础包 `io.github.xiaou61.plugento.<module>`，Java 25 + Spring Boot 4.1.1。

| 模块 | 职责 | 依赖的内部模块 | 数据表归属 |
| --- | --- | --- | --- |
| `plugento-common` | `Json`、`Digests`、`Texts`、`Errors`、`Numbers`、`AuditChanges` 等零业务工具 | 无 | 无 |
| `plugento-kernel-api` | 槽位契约、DTO、错误、分页、`TraceRecorder`、扩展 manifest 类型；不依赖 Spring/MyBatis | `plugento-common` | 无 |
| `plugento-kernel` | `SlotRegistry`、`ExtensionManager`、Run 编排与状态机、ToolGateway/Policy、ModelGateway、ContextBuilder、RunEventHub、ArtifactCollector、SecretBox、持久化、Trace 管线 | `common`、`kernel-api` | 18 张：14 业务/扩展/会话/运行 + `audit_logs` + 3 张 `trace_*` |
| `plugento-account` | 用户、工作区、成员角色、JWT + refresh 哈希链认证、`LocalIdentityProvider` | `common`、`kernel-api` | 5 张：`users/workspaces/memberships/refresh_tokens/workspace_settings` |
| `plugento-builtin-harness` | 默认 `HarnessEngine`（薄循环）、`AcpHarnessEngine` | `common`、`kernel-api` | 无 |
| `plugento-builtin-mcp` | `StdioMcpHost`（官方 MCP Java SDK）、`McpToolProvider`、工具懒启动/缓存/重连、stderr 日志环形缓冲 | `common`、`kernel-api` | 无 |
| `plugento-builtin-llm` | `OpenAiCompatibleModelProvider`（流式 + tool_calls 归一化） | `common`、`kernel-api` | 无 |
| `plugento-builtin-files` | `LocalFileStorage` | `common`、`kernel-api` | 无 |
| `plugento-web` | REST/SSE 控制器、`AuthFilter`、`AuditLogInterceptor`、CORS、OTLP HTTP/gRPC、`WebChannelAdapter` | `common`、`kernel-api`、`kernel`、`account` | 无 |
| `plugento-extension-sdk-java` | Java 扩展 SDK：`ExtensionManifestBuilder`、`ConfigField`、`SlotRegistration`、`PlugentoExtension`、testkit | `common`、`kernel-api` | 无 |
| `plugento-app` | Spring Boot 启动、`BuiltinExtensionsConfiguration` 装配、Flyway 迁移、`ModularityTest`、种子数据 | 全部模块 | 迁移脚本 |

### 2.1 依赖规则（`ModularityTest` 构建期强制）

- 允许方向：`app → 全部`；`web → kernel, account, kernel-api`；`account → kernel-api`；`kernel → kernel-api`；`builtin-* / extension-sdk-java → kernel-api`；所有模块可依赖 `common`。
- 跨模块源码只能 import 对方的 `.api.` 包（`app` 仅装配豁免）。
- 内核不得依赖任何 builtin 模块；依赖图不得有环。
- 每张表单一归属，跨模块取数走端口，不跨模块直接查表。

## 3. 14 个能力槽位

契约全部在 `plugento-kernel-api` 的 `io.github.xiaou61.plugento.kernel.api.*`，由 `SlotRegistry` 维护实现与 active 绑定；`BuiltinExtensionsConfiguration` 启动时注册/offer。

| 槽位（`SlotType`） | 中文名 | 契约 | 默认实现 | 其他可用实现 |
| --- | --- | --- | --- | --- |
| `HARNESS` | Harness 执行引擎 | `HarnessEngine` | `builtin-harness-default`（薄循环） | `harness-acp`（配置 `PLUGENTO_ACP_COMMAND` 后登记） |
| `MCP_HOST` | MCP 宿主 | `McpHost` | `builtin-mcp`（StdioMcpHost） | — |
| `TOOL_PROVIDER` | 工具提供者 | `ToolProvider` | `builtin-tool-provider-registry`（AggregateToolProvider 汇总 ToolRegistry） | — |
| `MODEL_PROVIDER` | 模型供应商 | `ModelProvider` | `builtin-llm-openai`（OpenAI 兼容） | — |
| `CONTEXT` | 上下文编排 | `ContextProvider` | `builtin-context-default`（ContextBuilder） | — |
| `CHANNEL` | 消息渠道 | `ChannelAdapter` | `builtin-channel-web` | — |
| `TRIGGER` | 触发器 | `TriggerProvider` | `builtin-trigger-manual` | — |
| `EXECUTOR` | 执行器 | `RunExecutor` | `builtin-executor-virtual`（虚拟线程） | `builtin-executor-platform`（固定 8 平台线程池） |
| `FILE_STORAGE` | 文件存储 | `FileStorage` | `builtin-files-local` | — |
| `POLICY` | 确认策略 | `PolicyProvider` | `builtin-policy-trust`（trusted 只读自动执行） | `builtin-policy-strict`（所有工具都需确认） |
| `IDENTITY` | 身份认证 | `IdentityProvider` | `builtin-identity-local` | — |
| `EXTENSION_SOURCE` | 扩展来源 | `ExtensionSource` | `builtin-source-local` | — |
| `TELEMETRY` | 遥测导出 | `TelemetryExporter` | `builtin-telemetry-logging` | — |
| `UI` | 插件 UI 宿主 | `UiHost` | `builtin-ui-host` | — |

- `SlotRegistry.register` 登记并设为 active；`offer` 只登记不改 active；`bind` 切换 active 并写 `capability_bindings`。
- 管理端「槽位绑定」按 4 组中文卡片展示，支持拖拽/点击切换。

## 4. 核心运行时链路

```
浏览器(工作台/管理端)
   │ REST/SSE  Bearer JWT
   ▼
AuthFilter ──► Controller ──► AuditLogInterceptor(@AuditAction, afterCompletion)
   │                              │
   ▼                              ▼
ChatService ──► Session/Run 状态机（runs 业务 MySQL 同步）
   │  1. 解析 AgentProfile + 技能组合
   │  2. ContextProvider 组装系统提示词/技能/附件/历史
   │  3. 写 TraceRecorder（run.started / LLM span / events 异步入队）
   ▼
HarnessEngine（SlotRegistry.HARNESS）
   ├──► ModelGateway ──► ModelProvider（OpenAI 兼容流式）
   │         └── usage_records / SSE message.delta
   └──► ToolGateway
            ├─ PolicyProvider 判定是否需要确认
            ├─ ConfirmationGate + SSE confirmation.required / POST /runs/{id}/confirm
            ├─ ToolRegistry ─► McpToolProvider ─► McpHost ─► 插件子进程(MCP stdio)
            ├─ ArtifactCollector ─► files(ARTIFACT)
            └─ TraceRecorder（TOOL span + confirmation events）
   ▼
RunEventHub（按 runId 分区 SSE） + TraceTransport（Redis Streams / 内存队列）
   ▼
TraceWorker ──批量──► TraceJdbc(MySQL trace_runs/trace_spans/trace_events)
```

## 5. 前端结构

pnpm workspace（`frontend/`）：

| 包 | 职责 |
| --- | --- |
| `apps/web` | 工作台 SPA：登录、Agent 选择、分页会话、消息流/SSE、技能/附件、确认卡、产物面板 |
| `apps/admin` | 管理端 SPA：分组导航 + 9 个页面、统一 `PagedTable`、抽屉/Modal 管理 |
| `packages/core` | 共享类型、`apiRequest`/`apiLogin`/`uploadForm`、`streamSse`、Token 存取 |
| `packages/ui` | 组件库封装：Ant Design 6 + Ant Design X 2 + ProComponents 3、白蓝主题 token、`PagedTable`、`AgentIcon`、全局 base.css |
| `packages/plugin-ui` | 插件 iframe UI 宿主 `PluginFrame`，实现 `plugin-ui/v1` postMessage 桥与安全校验 |

前端约定：业务应用只从 `@plugento/ui` 导入组件；颜色/圆角/阴影/CSS 变量集中在 `packages/ui/src/theme.tsx` 与 `packages/ui/styles/base.css`。

## 6. 数据与部署拓扑（逻辑）

```
[Browser] ──HTTPS/HTTP──► [Reverse Proxy]
                            ├── /              → apps/web 静态
                            ├── /admin/        → apps/admin 静态
                            ├── /api/          → backend :port
                            ├── /v1/traces     → backend :port（OTLP HTTP JSON/Protobuf）
                            └── /actuator/health → backend
[OTLP gRPC Client] ──4317──► backend
[backend] ──► MySQL（业务库 + trace 表，业务连接池 + Trace 独立连接池）
          ──► Redis/Valkey（Trace Streams 消费组）
          ──► 插件子进程（python/其他 MCP stdio）与数据目录 data/{files,artifacts,extensions}
          ──► LLM Provider（OpenAI 兼容，可经代理）
```

> 实际地址、端口映射、凭据、服务器信息不在仓库内记录，见部署环境本机配置与 [08-security-and-config.md](08-security-and-config.md)/[09-testing-and-delivery.md](09-testing-and-delivery.md)。

## 7. 关键架构决策索引

- 微内核 + 槽位 + SDK：[ADR-0001](adr/ADR-0001-microkernel-slots-and-sdks.md)
- 多 Agent 与市场：[ADR-0002](adr/ADR-0002-multi-agent-and-marketplace.md)
- 白蓝简约企业 UI（取代玻璃主题）：[ADR-0003](adr/ADR-0003-clean-white-blue-enterprise-ui.md)
- 统一分页与操作审计：[ADR-0004](adr/ADR-0004-pagination-and-audit-center.md)
- 运行追踪 MVP：[ADR-0005](adr/ADR-0005-agent-run-tracing-mvp.md)
- OTLP Protobuf/gRPC、采样与 Trace UI：[ADR-0006](adr/ADR-0006-otlp-protobuf-grpc-sampling-trace-ui.md)
- JWT `jti` 唯一性：[ADR-0007](adr/ADR-0007-jwt-jti.md)
- 扩展配置环境变量注入：[ADR-0008](adr/ADR-0008-extension-config-env-injection.md)
- Spec 元仓库：[ADR-0009](adr/ADR-0009-spec-meta-repo.md)
- 对齐业界实践（宪章/质量属性/需求追溯/自动校验）：[ADR-0010](adr/ADR-0010-align-spec-repo-with-industry-practices.md)

## 8. arc42 章节对照

本仓库采用按领域拆分的规格文件，而非单文件 arc42；对应关系如下：

| arc42 章节 | Plugento 落点 |
| --- | --- |
| 1 引言与目标（含质量目标） | [00-product-overview.md](00-product-overview.md)、[10-quality-attributes.md](10-quality-attributes.md) §1 |
| 2 约束 | [10-quality-attributes.md](10-quality-attributes.md) §4、[08-security-and-config.md](08-security-and-config.md) |
| 3 上下文与范围 | [00-product-overview.md](00-product-overview.md) §7、本文 §1/§6 |
| 4 解决方案策略 | [CONSTITUTION.md](CONSTITUTION.md)、本文 §2–§4 |
| 5 构建块视图 | 本文 §2–§3（模块/槽位）、[02-domain-data-model.md](02-domain-data-model.md) |
| 6 运行时视图 | 本文 §4、[07-audit-and-tracing.md](07-audit-and-tracing.md) |
| 7 部署视图 | 本文 §6、[09-testing-and-delivery.md](09-testing-and-delivery.md) §4 |
| 8 横切概念 | [07-audit-and-tracing.md](07-audit-and-tracing.md)、[08-security-and-config.md](08-security-and-config.md)、[04-frontend-ux.md](04-frontend-ux.md) |
| 9 架构决策 | [adr/README.md](adr/README.md) |
| 10 质量需求 | [10-quality-attributes.md](10-quality-attributes.md) §1–§3 |
| 11 风险与技术债 | [10-quality-attributes.md](10-quality-attributes.md) §5、[ROADMAP.md](ROADMAP.md) |
| 12 术语表 | [glossary.md](glossary.md) |
