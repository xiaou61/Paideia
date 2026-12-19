# ADR-0010 · 外部 Agent 独立成可选模块（连接器 + 沙箱，不使用槽位）

- 状态：Accepted
- 日期：2026-12-19
- 相关：[agents/agents-and-skills.md](../agents/agents-and-skills.md)、[architecture/overview.md](../architecture/overview.md)、[operations/security-and-config.md](../operations/security-and-config.md)

## 背景

Plugento 现有 14 个槽位（HARNESS、MODEL_PROVIDER、TOOL_PROVIDER、CONTEXT、POLICY 等）是给自建 Agent 的内核装配零件用的。用户还需要接入 Codex、Claude Code、Pi 这类完整的外部编码 Agent：它们自带执行循环、模型、工具与会话，不可能通过替换某个槽位来适配；硬塞进 HARNESS 槽位会让模型配置、技能注入、工具确认、Token 统计等语义错位，并污染内核。同时外部 Agent 会执行 shell、读写文件，直接跑在后端宿主环境风险过高；用户希望它是一个单独模块或配置，开启才有、不开启就没有。

## 决策

1. **两类执行体分离**：自建 Agent（`agent_kind=NATIVE`，走 `HarnessEngine` + 14 槽位）与外部 Agent（`agent_kind=EXTERNAL`，走连接器）是不同概念；14 个槽位保持不变，不新增“外部 Agent 槽位”。工作台复用同一会话/Run/SSE/追踪/审计外壳，通过 `AgentCatalogItem.kind` 区分。
2. **可选模块 `plugento-external-agent`**：默认关闭（`plugento.external-agents.enabled=false`）。关闭时不注册模块 Bean 与 MyBatis Mapper，管理端 `/api/v1/admin/external-agents/**` 返回 404，前端隐藏「外部 Agent」菜单，`/api/v1/agents` 只返回自建 Agent。端口定义在 `kernel-api`（`ExternalAgentProvider`、`ExternalAgentAdminApi`），`ChatService`/`AgentController` 通过 `ObjectProvider` 可选注入。
3. **连接器统一走 ACP（首选）**：`AcpExternalClient` 实现 ACP v1 JSON-RPC over stdio（initialize → session/new → session/prompt；session/update → 文本/工具事件；session/request_permission 按权限档自动答复；session/cancel）。内置 `claude-code`、`codex`、`pi` 三个模板（`npx -y` 启动对应 ACP 适配器），安装后默认未启用，由管理员配置凭据/沙箱并启用。
4. **会话与运行归属**：`agent_runtimes` 存连接器（`secret_env_enc` 由 `SecretBox` 加密，只回显 `secretKeys`）；`sessions`/`runs` 增加 `agent_kind`、`external_runtime_id`；外部 Run 复用 `runs`/`messages`/RunEventHub/Trace/审计，不写 `run_steps`，每次 Run 基于会话历史创建独立 ACP 会话。
5. **沙箱独立于槽位**：`SandboxLauncher` 支持 `LOCAL` 与 `DOCKER`。LOCAL 为受信任本机模式（独立会话工作区、清空宿主环境只留 PATH/HOME/LANG + 连接器 env、取消/超时杀进程树）；DOCKER 为推荐生产方式（`docker run --rm -i`、只挂载工作区、`--cap-drop ALL`、`no-new-privileges`、CPU/内存/PID 限制、仅 `-e KEY` 注入连接器 env、网络可配置）。每次运行复制上传附件到会话工作区，把文件列表附在 prompt 中。
6. **权限档兜底**：`READ_ONLY` 仅允许读/搜索类权限请求，`WORKSPACE_WRITE` 允许读/改/删/移动，`FULL_AUTO` 全部允许；权限请求通过 ACP 自动答复，边界由权限档 + 沙箱共同保证；外部 Agent 不走内核确认卡。
7. **观测与界面**：外部 Run 的文本/工具事件映射为现有 SSE（`message.delta`/`tool.started`/`tool.finished`/`run.finished`）；运行记录与追踪复用现有表；管理端新增「外部 Agent」页（条件显示）管理连接器与模板；工作台选择器标记「外部」并展示权限档/沙箱。

## 后果

- 正面：自建 Agent 的内核/槽位模型保持纯净；外部 Agent 可选、可关闭、配置独立；一套工作台外壳统一体验；密钥加密、沙箱隔离、权限档与审计可落地；支持后续通过新增 ACP 连接器扩展更多外部 Agent。
- 代价：多一个 Maven 模块、一张表和一组管理端接口；外部 Run 每次新建 ACP 会话（不做跨 Run 的 session resume），不回写产物到工作台 Artifacts；LOCAL 模式不是强安全边界，生产需用 DOCKER 或同等隔离；真实外部 CLI 的认证/镜像需运维配置。
- 约束：模块关闭时不得影响现有行为（现有测试以默认关闭运行）；`secretEnv` 不得出现在接口/审计/日志中；连接器命令属于管理员可信配置。

## 备选方案与否决原因

- 把 Codex/Claude Code/Pi 作为 `HARNESS` 槽位实现（扩展现有 `harness-acp`）：语义错位（模型/工具/技能/确认均由外部接管），需让内核感知外部会话与权限，污染槽位模型，否决。
- 常驻开启外部 Agent 模块：多数部署不需要且带来额外攻击面；改为默认关闭的可选模块，否决常驻方案。
- 直接在后端宿主进程运行外部 CLI：会继承宿主环境变量与文件访问权限，无法满足隔离要求，否决；保留 LOCAL 仅作开发/信任环境模式。
- 只支持 Docker：部署门槛高且开发调试不便；同时实现 LOCAL 与 DOCKER，由连接器配置选择，否决单模式方案。

## 参考

- `spec/agents/agents-and-skills.md`、`spec/architecture/overview.md`、`spec/operations/security-and-config.md`
- ACP 协议文档：<https://agentclientprotocol.com/protocol/v1/overview>
- 提交：外部 Agent 模块与界面实现（见 git 历史）
