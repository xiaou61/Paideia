# 01 · 总体架构

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19

## 1. 架构图

### 1.1 总体架构图

![Plugento 整体架构](diagrams/plugento-architecture.svg)

### 1.2 业务架构图

![Plugento 业务架构](diagrams/plugento-business-architecture.svg)

> 运行追踪专题架构与业务流程图见 [operations/audit-and-tracing.md](../operations/audit-and-tracing.md) 与 `diagrams/agent-run-tracing-*.svg`。

## 2. 后端 12 个 Maven 模块

坐标 `groupId=io.github.xiaou61`，基础包 `io.github.xiaou61.plugento.<module>`，Java 25 + Spring Boot 4.1.1。

| 模块 | 职责 | 依赖的内部模块 | 数据表归属 |
| --- | --- | --- | --- |
| `plugento-common` | `Json`、`Digests`、`Texts`、`Errors`、`Numbers`、`AuditChanges` 等零业务工具 | 无 | 无 |
| `plugento-kernel-api` | 槽位契约、DTO、错误、分页、`TraceRecorder`、扩展 manifest 类型、执行/模块端口（`AgentExecutionPort`/`AgentExecutionRequest`/`ModuleCatalog`/`PlatformModule`）与 `SecretCipher`；不依赖 Spring/MyBatis | `plugento-common` | 无 |
| `plugento-kernel` | `SlotRegistry`、`ExtensionManager`、Run 编排与状态机、ToolGateway/Policy、ModelGateway、ContextBuilder、RunEventHub、ArtifactCollector、SecretBox、持久化、Trace 管线 | `common`、`kernel-api` | 18 张：14 业务/扩展/会话/运行 + `audit_logs` + 3 张 `trace_*` |
| `plugento-account` | 用户、工作区、成员角色、服务端不透明会话 + HttpOnly Cookie 认证、`LocalIdentityProvider` | `common`、`kernel-api` | 6 张：`users/workspaces/memberships/auth_sessions/refresh_tokens(旧)/workspace_settings` |
| `plugento-builtin-harness` | 默认 `HarnessEngine`（薄循环）、`AcpHarnessEngine` | `common`、`kernel-api` | 无 |
| `plugento-builtin-mcp` | `StdioMcpHost`（官方 MCP Java SDK）、`McpToolProvider`、工具懒启动/缓存/重连、stderr 日志环形缓冲 | `common`、`kernel-api` | 无 |
| `plugento-builtin-llm` | `OpenAiCompatibleModelProvider`（流式 + tool_calls 归一化） | `common`、`kernel-api` | 无 |
| `plugento-builtin-files` | `LocalFileStorage` | `common`、`kernel-api` | 无 |
| `plugento-web` | REST/SSE 控制器、`AuthFilter`、`AuditLogInterceptor`、CORS、OTLP HTTP/gRPC、`WebChannelAdapter` | `common`、`kernel-api`、`kernel`、`account` | 无 |
| `plugento-extension-sdk-java` | Java 扩展 SDK：`ExtensionManifestBuilder`、`ConfigField`、`SlotRegistration`、`PlugentoExtension`、testkit | `common`、`kernel-api` | 无 |
| `plugento-external-agent` | 可选外部 Agent 运行底座模块（默认关闭）：运行底座 CRUD/自动补齐内置底座、ACP v1 客户端、Docker 云端沙箱与测试用 LOCAL 沙箱、`AgentExecutionPort`（supports/isAvailable/start）与 `ExternalAgentAdminApi` 实现、`PlatformModule` 注册 | `common`、`kernel-api` | 1 张：`agent_runtimes` |
| `plugento-app` | Spring Boot 启动、`BuiltinExtensionsConfiguration` 装配、Flyway 迁移、`ModularityTest`、种子数据 | 全部模块 | 迁移脚本 |

### 2.1 依赖规则（`ModularityTest` 构建期强制）

- 允许方向：`app → 全部`；`web → kernel, account, kernel-api`；`account → kernel-api`；`kernel → kernel-api`；`builtin-* / extension-sdk-java / external-agent → kernel-api`；所有模块可依赖 `common`。
- 跨模块源码只能 import 对方的 `.api.` 包（`app` 仅装配豁免）。
- 内核不得依赖任何 builtin 模块；依赖图不得有环。
- 每张表单一归属，跨模块取数走端口，不跨模块直接查表。
- `ArchitectureGuardTest` 额外强制的固定检查：`kernel-api` 不依赖 Spring/MyBatis；Controller 不直接 import 持久化层；`/api/v1` 写接口必须带 `@AuditAction`（`AuthController` 手动审计白名单）；前端业务应用不直接依赖 antd 系列（只通过 `@plugento/ui`）。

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

### 3.1 可选模块：外部 Agent 运行时（非槽位）

Codex、Claude Code、Pi 等外部 Agent 自带完整执行循环、模型与工具，**不占用 14 个槽位**，由独立可选模块 `plugento-external-agent` 提供：

- **模块注册表与能力清单**：可选模块启用时注册 `PlatformModule` Bean 声明 `ModuleDescriptor`（id、名称、能力 `capabilities`、管理菜单 `adminMenus`、依赖 `requires`）；内核 `ModuleRegistry`（实现 `ModuleCatalog` 端口）启动时校验 id 唯一与依赖完整，并通过 `GET /api/v1/capabilities` 对外返回能力集合与模块列表。前端只按能力清单渲染菜单/入口。
- **运行底座（Agent 的一种属性，不是独立 Agent）**：新建/编辑 Agent 时在「运行底座」选项里选择 `自建（NATIVE）` 或某个外部底座（内置 `claude-code` / `codex` / `pi`，可自定义）；外部底座由可选模块 `plugento-external-agent` 在 Docker 云端沙箱中执行。模块开启时自动为工作区补齐 3 个内置底座（默认启用、`sandbox_mode=DOCKER`、默认镜像 `plugento-agent-runtime:latest`（定义见 `docker/agent-runtime/`，内置 OpenClaude/Codex/Pi 的 ACP 适配器与包装脚本）、`FULL_AUTO`，可在管理端「运行底座」页修改命令/镜像/权限档/env/secretEnv）。
- **开关**：`plugento.external-agents.enabled`（默认 `false`）；关闭时不注册该模块 Bean/Mapper/PlatformModule，`/api/v1/admin/external-agents/**` 返回 404，能力清单不含 `external-agents`，管理端不显示「运行底座」菜单，Agent 的运行底座只能选 `NATIVE`；模块开启时注册 `PlatformModule`（id `external-agents`，能力 `external-agents`，管理菜单 `external`）。
- **泛化执行端口**：`kernel-api` 定义 `AgentExecutionPort`（`supports(kind)`、`isAvailable(workspaceId, kind)`、`start(AgentExecutionRequest, HarnessEventSink)`）与 `AgentCatalogContributor`（预留的目录贡献端口，当前外部模块不贡献独立 Agent）。`AgentProfile.runtime_kind` 决定运行底座：`NATIVE` 走内核默认 Harness 链路，其他值（如 `claude-code` / `codex` / `pi` 或自定义底座 key）由 `ChatService` 通用查找支持该 kind 的 `AgentExecutionPort` 启动；内核不引用任何具体可选模块类型。`AgentController` 返回 `AgentCatalogItem`（`kind=NATIVE/EXTERNAL`、`runtimeKind`），并聚合可选 `AgentCatalogContributor`。外部模块仍提供 `ExternalAgentAdminApi` 给管理端。
- **协议**：首选 ACP v1（JSON-RPC 2.0 over stdio）：`initialize` → `session/new` → `session/prompt`，`session/update` 归一化为 `HarnessEvent`（文本增量、工具调用、完成/失败），`session/request_permission` 按权限档自动答复，`session/cancel` 取消。模板：`claude-code`（`npx -y @zed-industries/claude-code-acp`）、`codex`（`npx -y @agentclientprotocol/codex-acp`）、`pi`（`npx -y pi-acp`）。
- **沙箱**：`SandboxLauncher` 支持 `LOCAL`（受信任本机进程：独立会话工作区、清理宿主环境仅保留 PATH/HOME/LANG + 连接器 env、取消时杀进程树）与 `DOCKER`（`docker run --rm -i`：只挂载会话工作区、`--cap-drop ALL`、`no-new-privileges`、CPU/内存/PID 限制、仅通过 `-e KEY` 注入连接器 env、可配置网络）。
- **状态与追踪**：`sessions`/`runs` 增加 `agent_kind`、`external_runtime_id`；外部 Run 复用 `runs`/`messages`/SSE/RunEventHub/Trace 与审计，不写 `run_steps`。

### 3.2 模型路由网关（独立 Go 服务 `gateway/`，MVP）

高级模型路由按 [ADR-0014](../adr/ADR-0014-model-config-context-window-and-routing-plugin.md) 作为插件化能力独立交付，不侵入 Java 内核（架构图见 [diagrams/model-routing-gateway.svg](diagrams/model-routing-gateway.svg)）：

- **形态**：`gateway/` 独立 Go 模块（Go 1.26 + `modernc.org/sqlite`，纯 Go 单二进制），提供数据面 `/v1/*` 与控制面 `/admin/api/*`（仅内网）；管理页面放在共享包 `frontend/packages/gateway-admin`，由 Plugento 管理端「路由网关」菜单（能力 `model-gateway`）承载，经 Java `GatewayAdminProxyController` `/api/v1/admin/gateway/**` 代理并复用系统 Cookie 会话与 ADMIN 校验（后端注入内部 Token，SSE 透传）；`apps/gateway` 仅作独立开发/可选入口，生产 nginx 8042 只暴露 `/v1/*` 与 `/healthz`。Plugento 把模型配置或外部底座的 Base URL 指向网关即可接入。
- **数据面**：`GET /v1/models`、`POST /v1/chat/completions`、`POST /v1/responses`；按模型别名查内存路由快照（`atomic.Pointer`，配置变更热更新），按优先级尝试 Provider 路由、按权重轮询 Provider 下多 Key；首字节返回前遇到 `401/403/404/408/429/5xx`/超时/网络错误自动切换 Key 或下一条路由，失败 Key 进入冷却（401/403 10 分钟、429 按 Retry-After 或 30 秒、其他 15 秒），成功即清除；SSE 原样透传并解析 usage（chat 与 responses 字段均兼容，缺省时用上下文/文本估算）。
- **控制面与存储**：SQLite 表 `providers / provider_keys / models / model_routes / client_keys / request_logs`；上游 Key 用加密盒（`PLUGENTO_GATEWAY_SECRET_KEY` 派生 AES-256-GCM）存储，只回显脱敏前缀；客户端虚拟 Key（`sk-plg-...`）只存 SHA-256 哈希、明文仅创建时返回一次；请求日志异步入队写入，记录路由轨迹、TTFT、耗时、速度、prompt/completion/cached tokens 与上下文分块。
- **实时流转图**：网关通过 `/admin/api/stream` SSE 推送 `request.started` / `route.decided` / `upstream.first_token` / `request.completed` / `request.failed`，经 Plugento 后端代理透传到管理端；管理 UI 用 SVG + `animateMotion` 实时绘制客户端 → 网关 → Provider 的流转动画、最近请求解释与上下文窗口分块。
- **边界**：MVP 不含 Anthropic `/v1/messages`、嵌入接口、语义缓存、多实例共享状态；暂不支持按 Agent 限额/路由规则（后续插件增强）。

## 4. 核心运行时链路

```
浏览器(工作台/管理端)
   │ REST/SSE  HttpOnly Cookie 会话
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
| `packages/gateway-admin` | 模型路由网关管理组件共享包（流转图、Provider/Key、模型路由、客户端 Key、请求日志、`GatewayClient` 上下文） |
| `apps/gateway` | 网关独立管理 SPA（开发/可选）：复用 `@plugento/gateway-admin`；构建产物输出到 `gateway/internal/web/dist` 供 Go embed |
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
[Gateway UI + /v1 + /admin/api] ──► [plugento-gateway :9000]（独立 Go 服务，可选）
                                      ├── SQLite gateway.db（Provider/Key/路由/请求日志）
                                      └── 上游 LLM Provider（OpenAI 兼容 / Responses，多 Key 轮询回退）
[OTLP gRPC Client] ──4317──► backend
[backend] ──► MySQL（业务库 + trace 表，业务连接池 + Trace 独立连接池）
          ──► Redis/Valkey（Trace Streams 消费组）
          ──► 插件子进程（python/其他 MCP stdio）与数据目录 data/{files,artifacts,extensions}
          ──► LLM Provider（OpenAI 兼容，可经代理或 plugento-gateway）
```

> 实际地址、端口映射、凭据、服务器信息不在仓库内记录，见部署环境本机配置与 [operations/security-and-config.md](../operations/security-and-config.md)/[operations/testing-and-delivery.md](../operations/testing-and-delivery.md)。

## 7. 关键架构决策索引

- 微内核 + 槽位 + SDK：[ADR-0001](../adr/ADR-0001-microkernel-slots-and-sdks.md)
- 多 Agent 与市场：[ADR-0002](../adr/ADR-0002-multi-agent-and-marketplace.md)
- 白蓝简约企业 UI（取代玻璃主题）：[ADR-0003](../adr/ADR-0003-clean-white-blue-enterprise-ui.md)
- 统一分页与操作审计：[ADR-0004](../adr/ADR-0004-pagination-and-audit-center.md)
- 运行追踪 MVP：[ADR-0005](../adr/ADR-0005-agent-run-tracing-mvp.md)
- OTLP Protobuf/gRPC、采样与 Trace UI：[ADR-0006](../adr/ADR-0006-otlp-protobuf-grpc-sampling-trace-ui.md)
- JWT `jti` 唯一性：[ADR-0007](../adr/ADR-0007-jwt-jti.md)
- 模型配置上下文窗口与路由插件化：[ADR-0014](../adr/ADR-0014-model-config-context-window-and-routing-plugin.md)
- 模型路由网关 MVP（Go + SQLite + 流转图）：[ADR-0015](../adr/ADR-0015-model-routing-gateway-mvp.md)
- 服务端不透明会话 + HttpOnly Cookie 认证（取代 JWT localStorage）：[ADR-0017](../adr/ADR-0017-opaque-session-cookie-auth.md)
- 扩展配置环境变量注入：[ADR-0008](../adr/ADR-0008-extension-config-env-injection.md)
- Spec 元仓库：[ADR-0009](../adr/ADR-0009-spec-meta-repo.md)
