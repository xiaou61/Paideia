# Plugento 参考开源项目笔记（0.0.1-rc.1）

> 调研日期：2026-12-18。数据来自 GitHub API 与各项目官方 README / 文档（见文末来源）。
> 原则：**只借鉴思路与架构，不复制代码**——n8n、Open WebUI、Dify、LobeHub 等为受限 / 自定义许可；Plugento 保持 MIT。

---

## 1. 项目一览

| 项目 | 定位 | Stars（2026-12-18） | License | 最值得借鉴 |
| --- | --- | --- | --- | --- |
| Dify + dify-plugin-daemon | 开源 LLM 应用 / Agent 平台 | 163k + 463 | 主仓 GitHub 标 NOASSERTION（自定义）；daemon Apache-2.0 | 插件分类完整（Tool / Model / Agent Strategy / Endpoint / Datasource / Trigger）；插件守护进程管理三种运行时；manifest 带权限 / 资源 / 隐私 |
| Goose（aaif-goose/goose） | MCP 原生通用 Agent（桌面 + CLI） | 57.8k | Apache-2.0 | Extensions = MCP servers；权限模式（Auto / Approve / Smart Approve）+ 逐工具权限；`goose acp` 当其他应用的 agent 后端；提示启用的工具数 < 25 |
| Open WebUI | 自托管 AI 平台 | 161k | 自定义（要求保留品牌） | 社区插件目录一键安装 + `valves` 配置表单；插件在服务端进程内跑 Python 的安全警告；已支持 ACP agents |
| LobeHub | Super-Agents 工作台 | 86.7k | GitHub 标 NOASSERTION | 100+ 包的 monorepo：`agent-runtime` / `tool-runtime` / `context-engine` / `model-runtime` / `chat-adapter-*` / `builtin-tool-*`；槽位拆分的参照，也是过度拆分的反面 |
| n8n | 工作流自动化 | 214.5k | Sustainable Use License（非 OSI） | 节点 / 凭据包化；社区节点风险说明（宿主机全权限、数据访问、破坏性升级）+ verified / blocklist / 可禁用机制 |
| Backstage | 开发者门户平台 | 35.1k | Apache-2.0 | "everything is plugin" 的成熟平台：插件目录、扩展点、设计规范；文档明确旧 frontend system 已迁移到新系统——插件 API 要长期兼容 |
| Coze Studio | 企业 Agent 开发平台 | 21.9k | Apache-2.0 | 插件 / 工作流 / 知识库 / 模型全栈；Go + React + 微服务 + DDD（重）；README 主动列公网部署安全风险（SSRF、代码节点、越权） |
| MCP Java SDK | MCP 官方 Java SDK | 3.8k | MIT | Client / Server、conformance 测试套件；我们 `builtin-mcp` 的协议层直接用它 |
| AgentScope Java | Java Agent 框架 2.x | 6.7k | Apache-2.0 | Event stream（32 类事件）、Permission System（allow / 需审批 / deny）、Middleware、Workspace & Sandbox、多 Agent、分布式会话 / 记忆——可作为默认 Harness 适配候选 |

---

## 2. 关键经验（我们吸收了什么）

### 2.1 槽位分类与成熟平台一致（设计被验证）

Dify 插件类型：**Tool、Model、Agent Strategy、Extension / Endpoint、Datasource、Trigger**。其中 [Agent Strategy](https://enterprise-docs.dify.ai/en/3.8.x/develop/plugins/getting-started/choose-plugin-type) 的定义就是 "the reasoning loop itself"（替换 Agent 如何思考），Endpoint 是让外部服务调用平台，Trigger 是上游事件触发；并且一个插件包可以组合多种类型（如 Tool + Endpoint）。

→ 这几乎就是我们的 `ToolProvider / ModelProvider / HarnessEngine / ChannelAdapter / ContextContributor / TriggerProvider` 槽位。**槽位分类不变**；manifest 的 `kind` 允许组合也符合行业方向。

### 2.2 权限闸门必须在内核，不能相信插件自报

- **MCP 规范**（2025-11-25 tools）：clients **MUST** consider tool annotations to be untrusted unless they come from trusted servers；clients **SHOULD** 对敏感操作要求用户确认、调用前展示工具输入、校验工具结果、设置超时、记录审计日志。
- **Goose**：`Completely Autonomous / Manual Approval / Smart Approval` 三种权限模式（文档注明 Autonomous 是默认），再加逐工具的 `Always Allow / Ask Before / Deny` 覆盖；文档提示 **across all extensions 启用的工具总数 < 25 时表现最好**。
- → 对 Plugento 的改动：
  - `PolicyGate` 只对 **builtin / verified** 扩展信任 `readOnlyHint`；**community / 未验证扩展默认所有工具走 CONFIRM**（即使标了只读）
  - 确认卡必须展示工具名与参数；工具结果校验后再回给模型
  - AgentProfile 工具白名单 + 提示每助手建议 ≤ 25 个工具

### 2.3 易安装 vs 安全的权衡

- **Open WebUI**：Tools / Functions / Pipes / Filters / Pipelines 是**在服务端进程内执行的任意 Python**。官方文档自己警告 "Only install from trusted sources… Malicious code can compromise your entire system"，但社区目录一键安装（"Get → 粘贴 → 启用 → 配 valves"）带来了极高普及度。
- **n8n**：community nodes 拥有宿主机完全权限、可访问工作流数据、升级可能破坏已有流程；对策是 **verified community nodes** 审核、**blocklist**、以及自托管可整体禁用（`N8N_COMMUNITY_PACKAGES_ENABLED=false`）。
- → 对 Plugento 的改动：
  - 坚持默认出进程（stdio MCP）隔离；插件不能直接跑在内核进程里
  - 扩展加 `trust_level`（`builtin / verified / community`）；管理端可禁用社区扩展；后续可加 blocklist
  - manifest 增加 `resource`（超时 / 内存 / 并发）与 `privacy`（数据使用说明），对齐 Dify manifest
  - rc.1 不做插件市场，只做本地目录 + zip 上传

### 2.4 插件守护进程与多运行时

- **Dify Plugin Daemon**（Go，独立服务）：统一管理插件生命周期，支持三种 runtime——local（子进程 + STDIN/STDOUT）、debug（TCP 监听调试）、serverless（HTTP，如 AWS Lambda）；Dify API 与 daemon 之间走 HTTP；配套 CLI（`dify plugin init`）、Plugin SDK、`uv` 管依赖。
- → 我们的 `PluginExecutor` SPI（stdio / HTTP / 预留 Docker）+ `McpHost` 边界方向一致。rc.1 只做本地 stdio；SDK 计划里加 `plugin init` 脚手架与 testkit。

### 2.5 外部 Harness 优先复用 ACP，不另造协议

- **ACP（Agent Client Protocol）** 把 app / editor ↔ agent 的通信标准化：本地 agent 以子进程 + stdio JSON-RPC，远程走 HTTP / WebSocket；JSON 表示尽量复用 MCP（[ACP Introduction](https://agentclientprotocol.com/get-started/introduction)）。
- **Goose** 可 `goose acp` 作为其他应用的 agent 后端；**Open WebUI** 也已通过 ACP 接 agents。
- → 对 Plugento 的改动：`HarnessEngine` 的外部进程适配**优先实现 ACP 客户端**（可直接接 goose 等 ACP agent），内核只负责把 ACP 事件归一化为 `RunEvent`；不再自造一套外部 Harness 协议（进程内 Java SPI 契约保留）。

### 2.6 默认 Harness 可用 AgentScope Java 2.x，但只能有一个闸门

- **AgentScope Java 2.0**（Apache-2.0，最新 2.0.5，2026-11）：已有 Event System（32 typed events）、Permission System（allow / require user approval / deny）、Middleware、Workspace & Sandbox、多 Agent orchestration、分布式会话 / 记忆（Redis / MySQL / PostgreSQL / OSS / COS）；2.1 在做 durable execution。
- 风险：它自带权限系统，我们内核也有 `PolicyGate`——两边都判会出现两个真相来源。
- → 结论：推荐 **AgentScope Java 2.x 适配作为默认 `HarnessEngine`**（薄端口包住）；**强制其工具调用回调内核 `ToolGateway`**，AgentScope 的权限结果只作参考 / 映射，最终以内核 `PolicyGate` 为准；如嫌重，内置薄循环是 rc.1 备选。

### 2.7 「一切皆插件」的复杂性反例

- **Backstage**：插件目录很大、需要设计规范，并从旧 frontend system 迁移到新系统（旧文档标 legacy）→ 契约要版本化，否则迁移成本高。
- **LobeHub**：`packages/` 下 100+ 个包（每个 builtin tool、每个 chat-adapter 都能是一个包）→ 槽位拆分可借鉴（agent-runtime / tool-runtime / model-runtime / context-engine / chat-adapter-* / builtin-tool-* / mcp-elicitation / observability-otel），但不能照搬到这种包数量。
- **Coze Studio**：Go 后端 + React 前端 + 微服务 + DDD，prompt / RAG / plugin / workflow 全栈，体量很重；README 自列公网安全风险。
- → Plugento 坚持微内核 + 10 模块 + 单 jar；不预做工作流搭建器 / RAG / 插件市场；先跑通 POC。

### 2.8 许可证提醒

- 可直接学习 / 链接文档：Apache-2.0（Goose、Coze Studio、Backstage、AgentScope）、MIT（MCP Java SDK）。
- 受限 / 自定义（**只借鉴思路，不复制代码**）：n8n（Sustainable Use License，非 OSI）、Open WebUI（保留品牌条款）、Dify 主仓（GitHub 标 NOASSERTION）、LobeHub（NOASSERTION）、Cherry Studio（AGPL-3.0）。
- Plugento 保持 **MIT**。

---

## 3. 对 0.0.1-rc.1 的具体落地（已写回架构 / 模块文档）

1. `PolicyGate` 信任分级：builtin / verified 才信 `readOnlyHint`；community / 未验证默认全部确认；确认卡展示参数；结果校验 / 超时 / 留痕按 MCP 规范
2. 默认 `McpHost` 的协议层改用官方 **MCP Java SDK**；`McpHost` 槽位保持可替换
3. 外部 Harness 适配改用 / 优先 **ACP**；`plugento-harness-protocol` 改为 `plugento-harness-acp`
4. manifest 补可选字段 `resource / privacy / label`；`extension_installations` 增加 `trust_level`
5. 权限模式借鉴 Goose：默认保持"可信只读自动、其余确认"，通过 `PolicyProvider` / `confirmation_policy_json` 支持逐工具策略；每助手建议 ≤ 25 个工具
6. 全部架构与模块统一归入 **0.0.1-rc.1**，不再预先拆 rc.2+

---

## 4. 明确不照搬

- 不做 Dify 式多服务 / serverless 插件运行时（rc.1 只本地 stdio）
- 不做 Open WebUI 式进程内任意 Python 插件
- 不做 LobeHub 式每个工具一个 package 的包数量
- 不做 Coze 式微服务 + DDD 重架构 / 可视化 builder
- 不把 AgentScope 自带权限判定当作第二闸门
- 不从受限许可项目抄代码

---

## 5. 来源（2026-12-18 访问）

- GitHub API：`repos/{langgenius/dify, langgenius/dify-plugin-daemon, n8n-io/n8n, open-webui/open-webui, lobehub/lobehub, aaif-goose/goose, coze-dev/coze-studio, backstage/backstage, modelcontextprotocol/java-sdk, agentscope-ai/agentscope-java, CherryHQ/cherry-studio, labring/FastGPT}`
- Dify Plugin Daemon README：https://github.com/langgenius/dify-plugin-daemon
- Dify 插件类型：https://enterprise-docs.dify.ai/en/3.8.x/develop/plugins/getting-started/choose-plugin-type
- Dify manifest：https://docs.dify.ai/en/develop-plugin/features-and-specs/plugin-types/plugin-info-by-manifest
- Goose README / 权限文档：https://github.com/aaif-goose/goose ；`documentation/docs/guides/managing-tools/{goose-permissions.md, tool-permissions.md}`
- ACP 介绍：https://agentclientprotocol.com/get-started/introduction
- MCP 规范（2025-11-25 tools）：https://modelcontextprotocol.io/specification/2025-11-25/server/tools
- MCP Java SDK：https://github.com/modelcontextprotocol/java-sdk
- AgentScope Java：https://github.com/agentscope-ai/agentscope-java
- Open WebUI 插件文档：https://docs.openwebui.com/ ；https://docs.openwebui.cc/features/extensibility/plugin/
- n8n 社区节点风险：https://docs.n8n.io/integrations/community-nodes/risks
- Backstage 插件文档：https://backstage.io/docs/plugins/
- LobeHub packages：https://github.com/lobehub/lobehub/tree/main/packages
- Coze Studio README：https://github.com/coze-dev/coze-studio
