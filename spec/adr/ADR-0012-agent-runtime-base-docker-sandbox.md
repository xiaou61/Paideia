# ADR-0012 · Agent 通过 runtime_kind 选择运行底座（外部底座走 Docker 云端沙箱）

- 状态：Accepted（修订 ADR-0010/ADR-0011 中的 Agent 建模）
- 日期：2026-12-19
- 相关：[agents/agents-and-skills.md](../agents/agents-and-skills.md)、[architecture/overview.md](../architecture/overview.md)、[architecture/data-model.md](../architecture/data-model.md)、[ADR-0010](ADR-0010-external-agents-runtime-and-sandbox.md)、[ADR-0011](ADR-0011-agent-execution-port-and-module-registry.md)

## 背景

实现外部 Agent 时把 Codex / Claude Code / Pi 做成了独立的“连接器/外部 Agent 条目”，在管理端单独维护连接器与模板、在工作台目录里与自建 Agent 并列。用户指出理解偏了：**外部底座应当是在新建/编辑 Agent 时选择“运行底座”**——Agent 仍然是一个 Agent（Agent 市场里创建、可分技能/图标/分类），只是它的执行底座可选自建（Plugento 内置）或 Claude Code / Codex / Pi；并且当前这些外部底座直接用 Docker（云端服务器上的 Docker 沙箱）执行即可。

## 决策

1. **Agent 单一实体 + `agent_profiles.runtime_kind`**：新增迁移 `V20261219220000__agent_runtime_kind.sql`，`runtime_kind VARCHAR(64) NOT NULL DEFAULT 'NATIVE'`；`AgentProfileApi.AgentProfileView/Input` 返回/接收 `runtimeKind`；`NATIVE` 走内核 `HarnessEngine` + 14 槽位；其他值对应 `agent_runtimes.runtime_key`（`claude-code` / `codex` / `pi` 或自定义底座）。非 `NATIVE` 时 `systemPrompt` 允许为空，管理端 Agent 弹窗隐藏模型/技能/提示词并提示由 Docker 云端沙箱执行。`AgentProfileService.normalizeRuntimeKind` 统一规范化（`NATIVE` 大写；其他小写 `^[a-z0-9][a-z0-9-]*$`）。
2. **运行底座定义（`agent_runtimes`）自动补齐**：可选模块开启后，首次访问/`isAvailable` 时为工作区自动补齐 `claude-code`（`npx -y @zed-industries/claude-code-acp`）、`codex`（`npx -y @agentclientprotocol/codex-acp`）、`pi`（`npx -y pi-acp`）三个内置底座，默认启用、`sandbox_mode=DOCKER`、默认镜像 `node:22-bookworm-slim`（`PLUGENTO_EXTERNAL_DEFAULT_DOCKER_IMAGE` 可覆盖）；管理员在管理端「运行底座」页（能力接入分组，由 `/api/v1/capabilities` 驱动）维护镜像、容器内启动命令、权限档、env/secretEnv 与启停；模板 API 保留兼容，但管理端不再使用模板卡片/独立连接器概念。
3. **Docker 云端沙箱为默认/推荐执行方式**：`PLUGENTO_EXTERNAL_DEFAULT_SANDBOX_MODE` 默认 `DOCKER`；管理端沙箱选项只提供 `DOCKER（云端容器沙箱）`；`LOCAL` 模式仅保留给内部/测试（集成测试用 `python` 脚本验证 ACP 协议）。Docker 运行参数沿用 ADR-0010（`--rm -i`、只挂载工作区 `/workspace`、`--cap-drop ALL`、`no-new-privileges`、CPU/内存/PID 限制、`-e KEY` 注入底座 env、`PLUGENTO_EXTERNAL_DOCKER_NETWORK` 控制网络、取消/超时杀进程并 `docker rm -f`）。
4. **会话/运行链路调整**：会话只绑定 `agentProfileId`，`ChatApi.createSession` 恢复 4 参数，移除 `externalRuntimeId` 入参与 `SessionView.externalRuntimeId`（`sessions.external_runtime_id` 列保留但不再使用）；`ChatService` 解析 AgentProfile 的 `runtimeKind`：`NATIVE` 走内置 Harness，否则通过泛化的 `AgentExecutionPort.supports(kind)` / `isAvailable(workspaceId, kind)` 查找端口（外部模块实现 `supports` 为任何非 NATIVE kind，`isAvailable`/`start` 按 `runtime_key` 查启用底座）；`AgentExecutionRequest` 携带 kind + AgentProfile id。`runs/sessions.agent_kind` 记录运行底座 kind，迁移 `V20261219230000__widen_agent_kind.sql` 将两列放宽到 `VARCHAR(64)`。
5. **目录与工作台**：`AgentCatalogItem` 增加 `runtimeKind`；`AgentController` 根据 `runtimeKind` 计算 `kind=NATIVE/EXTERNAL`（`AgentCatalogContributor` 端口保留但当前无贡献者）；工作台 Agent 选择器/卡片对非 NATIVE Agent 显示「外部」标签，顶栏显示 `外部 Agent · 底座：<runtimeKind>`，隐藏技能与工具确认并提示由 Docker 云端沙箱独立执行；新建会话始终发送 `agentProfileId`。
6. **规格与守卫**：更新架构/数据模型/API/Agent/前端/安全配置/测试文档与术语；`ExternalAgentIntegrationTest` 覆盖“建底座 → 创建 Agent 选 runtimeKind → /agents → 建会话 → ACP 运行 → 能力/审计/停用校验”；`ArchitectureGuardTest`、`ModularityTest`、`ModuleRegistryTest` 保持通过。

## 后果

- 正面：Agent 建模统一（一个 Agent 实体 + 运行底座属性），创建体验符合直觉；管理端只需维护“运行底座”配置；Docker 云端沙箱成为外部底座默认执行方式；未来新增底座只需加一条底座配置并在 Agent 里可选。
- 代价：`sessions.external_runtime_id` 与 `SessionView.externalRuntimeId` 废弃（列保留不删）；`agent_runtimes` 中旧的 `demo-acp`/LOCAL 数据需清理或改为 DOCKER；真实外部底座仍需可用镜像与凭据（默认镜像从 Docker 源拉取，受限环境需在管理端更换镜像地址）。
- 约束：模块关闭时 Agent 只能选 `NATIVE`；非 NATIVE 底座的 Agent 不注入技能/系统提示词，不触发内核工具确认。

## 备选方案与否决原因

- 独立“外部 Agent 连接器条目”（原实现）：用户明确纠正，偏离“新建 Agent 选择运行底座”的心智模型，否决并替换。
- 为每个外部底座在 Agent 表里重复配置镜像/命令/凭据：重复且难维护；底座配置集中在 `agent_runtimes`、Agent 只引用 `runtime_kind`，否决。
- 默认 LOCAL 本机执行：用户要求目前走 Docker 云端；LOCAL 仅测试保留，否决作为默认。

## 参考

- `spec/agents/agents-and-skills.md` §6、`spec/architecture/data-model.md`、`spec/api/api.md`
- 提交：Agent 运行底座建模与 Docker 云端沙箱默认（见 git 历史）
