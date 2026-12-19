# Plugento 模块划分（0.0.1 · 构思阶段）

> 配套：[架构设计](plugento-architecture.md) · [整体架构大图](plugento-architecture.svg) · [业务架构图](plugento-business-architecture.svg) · [实现计划](plugento-implementation-plan.md) · [参考项目笔记](plugento-references.md)
> 版本口径：构思 / POC 阶段统一记为 **0.0.1**，迭代切 `0.0.1-rc.N`；**本文全部内容都属于 `0.0.1-rc.1` 的范围**。

---

## 1. 仓库总览

```
plugento/
├── backend/                          # Java 25 · Spring Boot 4.1 · Maven 多模块
│   ├── pom.xml                       # 父 POM
│   ├── plugento-common/              # 零依赖通用工具（JSON / 摘要 / 文本 / 错误）
│   ├── plugento-kernel-api/          # 槽位契约 & 事件模型（无 Spring）
│   ├── plugento-kernel/              # 微内核运行时 + 持久化
│   ├── plugento-account/             # 账号 / 工作区 / 成员 / 认证
│   ├── plugento-builtin-harness/     # 默认 HarnessEngine
│   ├── plugento-builtin-mcp/         # 默认 McpHost + McpToolProvider
│   ├── plugento-builtin-llm/         # 默认 ModelProvider（OpenAI 兼容）
│   ├── plugento-builtin-files/       # 默认 FileStorage（本地目录）
│   ├── plugento-web/                 # REST / SSE / 鉴权 / 静态托管 / Web 渠道
│   ├── plugento-extension-sdk-java/  # Java 扩展 SDK + testkit
│   └── plugento-app/                 # 启动装配、Flyway、ModularityTest、种子
├── frontend/                         # pnpm workspace
│   ├── apps/web/                     # 工作台 SPA
│   ├── apps/admin/                   # 管理端 SPA
│   └── packages/
│       ├── ui/                       # 组件库：Ant Design 6 + Ant Design X 2 + ProComponents 3 封装白蓝主题
│       ├── core/                     # API 客户端、SSE、共享类型
│       └── plugin-ui/                # 插件 UI 宿主（iframe + plugin-ui/v1）
├── plugins/
│   ├── excel/                        # 参考工具插件（Python · MCP stdio）
│   └── _template/                    # 插件模板
├── skills/                           # 内置技能模板（markdown）
├── sdk/                              # 多语言 SDK 与协议
│   ├── plugin-sdk-python/
│   ├── plugin-sdk-ts/
│   ├── plugin-sdk-java/
│   ├── harness-acp/
│   └── channel-sdk/
├── docs/
└── scripts/
```

---

## 2. 后端 11 个模块

坐标：`groupId = io.github.xiaou61`，`artifactId = plugento-<module>`，基础包 `io.github.xiaou61.plugento.<module>`。

| 模块 | 职责 | 对外端口（包根） | 依赖 | 拥有的表 | 范围 |
| --- | --- | --- | --- | --- | --- |
| `plugento-common` | 跨模块通用工具：Jackson 3 `Json`、`Digests`（SHA-256）、`Texts`（截断）、`Errors`（异常消息链）、`Numbers`（安全解析） | `io.github.xiaou61.plugento.common.util` | 仅 JDK + Jackson | 无 | rc.1 |
| `plugento-kernel-api` | 槽位契约、`HarnessRequest / HarnessEvent`、`RunEvent`、`ToolDescriptor`、`plugin.json` 模型、扩展生命周期类型、错误码 / ID | 全部契约接口与 DTO | 仅 JDK（不依赖 Spring / MyBatis） | 无 | rc.1 |
| `plugento-kernel` | SlotRegistry、ExtensionManager、Run 编排与状态机、ToolGateway + PolicyGate、ModelGateway、ContextBuilder、EventBus / Outbox、SecretBox、FileGateway / ArtifactCollector、MySQL 持久化 | `KernelRunApi`、`KernelAdminApi` | kernel-api | 15 张（见第 6 节） | rc.1 |
| `plugento-account` | 用户、认证（JWT + 不透明 refresh 哈希链）、工作区、成员与角色（默认 `IdentityProvider`） | `AccountApi`、`WorkspaceApi` | kernel-api | 5 张（见第 6 节） | rc.1 |
| `plugento-builtin-harness` | 默认 `HarnessEngine`（AgentScope Java 2.x 适配，或内置薄循环；工具调用回调内核 ToolGateway） | 实现 `HarnessEngine` | kernel-api | 无 | rc.1 |
| `plugento-builtin-mcp` | 默认 `McpHost`（基于官方 MCP Java SDK 的 stdio + Streamable HTTP 客户端、进程托管）+ `McpToolProvider` | 实现 `McpHost`、`ToolProvider` | kernel-api | 无 | rc.1 |
| `plugento-builtin-llm` | 默认 `ModelProvider`（OpenAI 兼容，流式 + tool_calls 归一化） | 实现 `ModelProvider` | kernel-api | 无 | rc.1 |
| `plugento-builtin-files` | 默认 `FileStorage`（本地目录） | 实现 `FileStorage` | kernel-api | 无 | rc.1 |
| `plugento-web` | REST / SSE 控制器、统一鉴权过滤器、CORS、Web `ChannelAdapter`、SPA 静态托管 | —（HTTP 层） | kernel、account、kernel-api | 无 | rc.1 |
| `plugento-extension-sdk-java` | Java 扩展 SDK：SPI 注册、配置绑定、manifest 构建器、契约测试 testkit | SDK 公共 API | kernel-api | 无 | rc.1 |
| `plugento-app` | Spring Boot 启动、Flyway 迁移、模块装配、`ModularityTest`、种子数据 | — | 全部模块 | 迁移脚本、devdata | rc.1 |

---

## 3. 模块内分层

```
plugento-<module>/src/main/java/io/github/xiaou61/plugento/<module>/
├── api/            # 对外端口接口 + DTO（其他模块唯一可依赖的包）
├── application/    # 用例服务、事务边界、事件订阅
├── domain/         # 实体、值对象、领域策略
└── infrastructure/ # MyBatis mapper、外部适配器、MCP client
```

`plugento-kernel` 的业务代码在 `application / domain` 下按子域分包：

```
kernel/
├── extension/   # manifest 校验、安装 / 升级回滚、生命周期状态机
├── slot/        # SlotRegistry、capability_bindings、默认绑定
├── run/         # RunOrchestrator、RunStateMachine、确认、取消
├── tool/        # ToolGateway、PolicyGate、ToolResult 归一化
├── model/       # ModelGateway、Profile 选择、限流、计量
├── context/     # ContextBuilder、Skills
├── event/       # EventBus、Outbox
├── security/    # SecretBox、RunContext
└── files/       # FileGateway、ArtifactCollector
```

---

## 4. 依赖规则（构建期强制）

```
plugento-app            ──> 全部模块（只做装配，不含业务）
plugento-web            ──> plugento-kernel, plugento-account, plugento-kernel-api
plugento-account        ──> plugento-kernel-api
plugento-kernel         ──> plugento-kernel-api
plugento-builtin-*      ──> plugento-kernel-api
plugento-extension-sdk-java ──> plugento-kernel-api
（除 kernel-api / SDK 外，各实现模块可依赖 plugento-common 的工具类）
```

- **内核不依赖任何 builtin**：内置扩展由 `app` 装配并经 `SlotRegistry` 注册，与第三方扩展同一条路径
- 模块间只能 import 对方 `api` 包；禁止访问 `application / domain / infrastructure`，由 `ModularityTest` 构建期拦截
- `kernel-api` 只放契约与 DTO，不依赖 Spring / MyBatis（SDK 作者要直接依赖它）
- **单一数据所有者**：每张表只归属一个模块；跨模块取数走端口，不跨模块查表

---

## 5. 契约 → 默认实现 → 可替换

契约接口全部定义在 `plugento-kernel-api`，默认实现只是"第一个实现"：

| 槽位 | 默认实现（模块） | 可替换实现 | 范围 |
| --- | --- | --- | --- |
| `HarnessEngine` | `plugento-builtin-harness`（AgentScope Java 2.x 适配，或内置薄循环） | AgentScope 适配 / **ACP 客户端适配（接 goose 等）** / 外部 Harness 进程 | rc.1 |
| `ModelProvider` | `plugento-builtin-llm` | 厂商原生 SDK / Ollama | rc.1 |
| `ToolProvider` | `plugento-builtin-mcp` 的 `McpToolProvider` + kernel 内置工具 | 原生 SDK 工具 / OpenAPI 工具 | rc.1 |
| `McpHost` | `plugento-builtin-mcp`（官方 MCP Java SDK） | 第三方 MCP 平台 / 网关 | rc.1 |
| `FileStorage` | `plugento-builtin-files` | S3 / OSS / MinIO | rc.1 |
| `PolicyProvider` | kernel 默认规则（可信只读自动，其余确认） | 企业自定义策略扩展 | rc.1 |
| `IdentityProvider` | `plugento-account` 本地账号 | OIDC / LDAP | rc.1 |
| `PluginExecutor` | `plugento-builtin-mcp`（stdio + HTTP） | Docker / WASM | rc.1 |
| `ExtensionSource` | kernel（本地目录 + zip 上传） | 远程 registry / Git | rc.1 |
| `TelemetryExporter` | kernel（日志 + Micrometer） | OpenTelemetry | rc.1 |
| `ChannelAdapter` | `plugento-web`（Web / SSE） | 钉钉 / 企微 / 飞书 | rc.1 |
| `TriggerProvider` | kernel（手动触发） | Cron / Webhook | rc.1 |
| `ContextContributor` / `MemoryProvider` / `Retriever` | kernel（会话历史） | 长期记忆 / RAG | rc.1 |
| `UiExtensionHost` | `frontend/packages/plugin-ui`（`plugin-ui/v1`） | 自定义宿主 / 主题 | rc.1 |

> 外部 Harness 适配优先复用 **ACP（Agent Client Protocol）**；`builtin-mcp` 的协议层使用官方 **MCP Java SDK**。二者都是槽位契约的实现细节，不影响可替换性。

---

## 6. 数据表归属（20 张）

| 归属模块 | 表 |
| --- | --- |
| `plugento-account`（5） | `users`、`workspaces`、`memberships`、`refresh_tokens`、`workspace_settings` |
| `plugento-kernel`（15） | `extension_installations`、`extension_install_versions`、`extension_configs`、`capability_bindings`、`agent_profiles`、`skills`、`sessions`、`messages`、`runs`、`run_steps`、`files`、`llm_profiles`、`usage_records`、`event_outbox`、`audit_logs` |
| builtin 模块 | 无表（无状态适配器；临时文件与扩展包在数据目录） |

- 迁移位置：`plugento-app/src/main/resources/db/migration/V<14 位时间戳>__描述.sql`
- 测试种子：`db/devdata`（不进生产迁移）
- 时间存 UTC；SQL 只写在 mapper 里；标识符小写 snake_case

---

## 7. 前端模块

| 模块 | 职责 | 依赖 |
| --- | --- | --- |
| `apps/web` | 工作台：登录、会话、消息流、工具调用卡、确认卡、Artifact 面板、技能卡 | `packages/ui`、`packages/core` |
| `apps/admin` | 管理端：分组导航、Agent 市场、技能市场、模型 Profile、扩展、可视化槽位绑定、成员、运行记录、用量、操作日志（统一分页） | `packages/ui`、`packages/core` |
| `packages/ui` | 组件库：Ant Design 6 + Ant Design X 2 + ProComponents 3 封装、白蓝主题、`PagedTable` 统一分页 | 无（不依赖 core / router / 网络） |
| `packages/core` | API 客户端、SSE 客户端、类型（OpenAPI 生成）、会话共享逻辑 | 无 UI 依赖 |
| `packages/plugin-ui` | 插件 UI 宿主：iframe + `plugin-ui/v1` postMessage 桥 | 无 app 依赖 |

依赖方向单向：`apps → packages`；`packages/ui` 不得依赖 `packages/core`。前端路由守卫只做界面分流，后端接口是唯一授权边界。

---

## 8. 0.0.1-rc.1 范围

本文档全部内容都属于 **`0.0.1-rc.1`**，不再拆 rc.2 / rc.3 / rc.4。

| 模块 | `0.0.1-rc.1` 交付 |
| --- | --- |
| `kernel-api` | 全部槽位契约、Run / Harness / Model / Tool / 扩展与确认事件模型 |
| `kernel` | SlotRegistry、Run 编排 + 状态机、ToolGateway + PolicyGate、ModelGateway、ContextBuilder、ExtensionManager、槽位绑定、ArtifactCollector、FileGateway、事件 / 持久化、运行记录与用量 |
| `account` | 登录 / JWT / 工作区 / 成员 / 角色 |
| `builtin-harness` | 默认 Harness 实现（AgentScope Java 2.x 适配，或内置薄循环；工具调用回调内核 ToolGateway） |
| `builtin-mcp` | 基于官方 MCP Java SDK 的 stdio + Streamable HTTP `McpHost` + `McpToolProvider`、插件日志 / 健康 |
| `builtin-llm` | OpenAI 兼容流式 + tool_calls 归一化 |
| `builtin-files` | 本地 `FileStorage` |
| `web` | 登录、会话、SSE 聊天、工作台 API、管理端 API、Web 渠道、静态托管 |
| `extension-sdk-java` | 扩展 SDK + testkit |
| `app` | 启动、Flyway、`ModularityTest`、种子 |
| `frontend/apps/web` | 登录、工作台三栏（会话 / 消息流 / Artifact）、工具调用卡、确认卡、技能卡 |
| `frontend/apps/admin` | 扩展、槽位绑定、模型、助手、技能、成员、运行记录 |
| `frontend/packages/plugin-ui` | 插件 UI 宿主协议 |
| `plugins/excel` | 4 个工具 + 对账技能；`plugins/_template` |
| `sdk/*` | `plugin-sdk`（Python / TS / Java）、harness ACP 适配、`channel-sdk`、`ui-sdk`、`testkit` |

**0.0.1-rc.1 的 POC 验收**：上传两张 Excel → 一句话 → 拿到差异表，全程可见工具调用与确认。

---

## 9. 边界约定

- 跨模块公共 API 只有 `kernel-api` 里的契约；改动按 `contractVersion` 兼容演进
- 新增能力三问：**能不能做成插件？能不能做成槽位实现？能不能做成适配器？** 三者都不是才改核心
- 表只归一个模块；跨模块拿数据走端口
- 模块间禁止循环依赖；构建期由 `app` 的 `ModularityTest` 拦截
- 扩展可信等级 `trust_level`（builtin / verified / community）：未验证扩展的工具 annotations 不被信任，默认全部确认；管理端可禁用社区扩展
