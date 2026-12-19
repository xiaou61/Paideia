# 05 · 多 Agent、技能与市场

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19

## 1. 模型

Plugento 不是单 Agent 配置：工作区可维护多个 `AgentProfile`，每个 Agent = 系统提示词 + 模型 Profile + 分类/图标 + 一组技能 Key；工作台可为不同会话选择不同 Agent；技能同样支持“市场”（插件技能、技能模板、自定义技能）。“市场”在 rc.1 是**管理端页面 + 模板安装**形态，不涉及外部公网注册表。

```
AgentProfile 1 ── N（skill_keys_json）──► SkillKey（插件技能 / 自定义技能）
Session ──► AgentProfile（创建时指定；缺省取默认 Agent；无默认回退 workspace 1 默认）
Run ──► AgentProfile（会话绑定）+ 本次临时 skillKey
```

## 2. AgentProfile 字段

取自 `agent_profiles` 表与 `AgentProfileView`：

| 字段 | 说明 |
| --- | --- |
| `id` / `workspaceId` | 工作区隔离 |
| `name` | 必填，同工作区唯一（模板安装重名报错） |
| `icon` | emoji（默认 `🤖`）或上传后的 `/api/v1/agent-icons/...` URL（最多 255 字符） |
| `description` | 简介 |
| `category` | 默认 `通用`；管理端候选：通用/办公/财务/研发/数据分析/客服 |
| `systemPrompt` | 注入系统提示词 |
| `modelProfileId` | 可空，空则使用默认模型 Profile |
| `skillKeys` | 绑定技能 Key 列表（去重、规范化） |
| `isDefault` / `enabled` | 默认 Agent 只能一个；停用后不出现在工作台 `/agents` |

### 2.1 官方 Agent 模板（`AgentProfileService.TEMPLATES`）

| templateKey | 名称 | 图标 | 分类 | 绑定技能 |
| --- | --- | --- | --- | --- |
| `office-assistant` | 通用办公助手 | 🤖 | 通用 | — |
| `excel-reconciler` | Excel 对账专员 | 📊 | 财务 | `excel-reconcile` |
| `text-analyst` | 文本洞察助手 | 📝 | 办公 | — |
| `finance-reviewer` | 财务审阅助手 | 🧾 | 财务 | `excel-reconcile` |
| `prd-writer` | 需求分析助手 | 📋 | 研发 | — |

模板安装 = 复制提示词/图标/分类/技能组合创建新的 AgentProfile，不保留到模板的引用。

### 2.2 图标上传

- 接口：`POST /api/v1/agent-profiles/icon`（管理员），multipart 字段 `file`；限制 ≤1MB，按 Content-Type 与文件头 magic 校验 PNG/JPG/WebP/GIF，拒绝伪装扩展名。
- 存储：`data/files/agent-icons/<uuid>.<ext>`；返回 URL `/api/v1/agent-icons/<fileName>`。
- 读取：`GET /api/v1/agent-icons/{fileName}` 公开（`AuthFilter` 放行 GET），`Cache-Control` 长缓存与 `X-Content-Type-Options: nosniff`，文件名白名单校验防路径穿越。
- 审计：`agent.icon.upload`。工作台与管理端统一以 `AgentIcon` 展示（图片或 emoji 回退）。

## 3. 技能体系

技能是“可复用提示词模板”，不是可执行工具；工具来自插件。两类来源：

| 来源 | 存储 | 管理 |
| --- | --- | --- |
| 插件技能 | 插件目录 `skills/*.md`，在 `plugin.json.skills[]` 声明 | 随插件加载，只读；当前 `excel` 插件提供 `excel-reconcile` |
| 自定义技能 | `skills` 表（workspace_id + skill_key 唯一） | 管理端 CRUD 或模板安装 |

- `skillKey` 规则：`^[a-z0-9][a-z0-9-]*$`；不可与插件技能重复（列表合并时插件优先）。
- 工作台 `GET /api/v1/skills` 返回合并后的启用技能（插件技能 + 已启用自定义技能），供输入区勾选（单选，可取消）。

### 3.1 官方技能模板（`SkillAdminService.TEMPLATES`）

| key | 名称 | 说明 |
| --- | --- | --- |
| `meeting-minutes` | 会议纪要整理 | 议题/结论/待办/负责人/截止时间，未明确标“待确认” |
| `weekly-report` | 周报生成 | 本周完成/关键进展/问题与风险/下周计划，可量化 |
| `data-cleaning` | 表格数据清洗 | 先检查列结构与数据质量，出方案确认后再写入结果文件 |
| `email-polish` | 商务邮件润色 | 保留事实、不新增承诺；主题/正文/结尾 |
| `contract-review` | 合同要点审阅 | 提取主体/金额/期限/违约责任/付款方式等，列风险与待法务确认事项 |

- 模板安装写为自定义技能记录；`GET /admin/skills/templates` 返回已安装标记；重复安装报冲突。
- 技能 CRUD：管理端 `/api/v1/admin/skills`（POST 默认 `enabled=true`，可自定义 key 或自动生成）；审计 `skill.create/update/delete`。

## 4. 运行时组合逻辑（`ChatService`）

1. **创建会话**：`POST /sessions {title?, agentProfileId?}`；未传则取工作区默认启用 Agent；`sessions.agent_profile_id` 落库。
2. **发起运行**：`POST /sessions/{id}/runs {content, attachmentIds, skillKey?}`。
   - 取会话绑定 Agent（若已删除/停用回退默认 Agent）；
   - `buildSkillPrompt(workspaceId, agentProfile, skillKey)`：先合并 AgentProfile 的 `skillKeys`，再追加本次请求的 `skillKey`，去重后逐个解析提示词（插件技能→插件定义；自定义技能→`skills.prompt_md`），注入系统提示词；
   - 其余系统提示词 = Agent `systemPrompt` + 技能区块；附件登记为上传文件并在上下文引用；
   - 运行记录写入 `runs`（含 `agent_profile_id`、`skill_key`），之后由 Harness 执行模型/工具循环。
3. **展示**：顶栏显示当前 Agent 名称/分类/绑定技能；技能标签点击后预填输入提示；运行详情与审计记录 Agent/技能上下文。

## 5. API 摘要

- 工作台：`GET /api/v1/agents`、`GET /api/v1/skills`、`POST /api/v1/sessions`。
- 管理端：`/api/v1/agent-profiles`（CRUD、`GET /templates`、`POST /templates/{key}/install`、`POST /icon`）、`/api/v1/agent-icons/{fileName}`、`/api/v1/admin/skills`（CRUD、`GET /templates`、`POST /templates/{key}/install`）。
- 详细字段/状态码见 [api/api.md](../api/api.md) 与 [architecture/data-model.md](../architecture/data-model.md)。

## 6. 外部 Agent（可选模块，默认关闭）

自建 Agent 与外部 Agent 是**两类不同的执行体**：自建 Agent 走内核 `HarnessEngine` + 14 槽位 + 模型配置/技能/MCP 工具/工具确认；外部 Agent（Codex、Claude Code、Pi 等）自带执行循环、模型与工具，**不占用槽位**，由可选模块 `plugento-external-agent` 独立提供（`plugento.external-agents.enabled=false` 默认关闭；关闭时管理端无菜单、接口 404、工作台只显示自建 Agent）。

- **连接器配置（`agent_runtimes`）**：`runtimeKey`、名称/图标/分类/简介、`protocol=ACP`、`command_json`（启动命令）、`sandboxMode(LOCAL/DOCKER)`、`sandboxImage`、`permissionMode(READ_ONLY/WORKSPACE_WRITE/FULL_AUTO)`、`env`（非密钥）、`secretEnv`（AES-256-GCM 加密，只返回 `secretKeys`）、`enabled`。
- **模板**：`claude-code`（`npx -y @zed-industries/claude-code-acp`）、`codex`（`npx -y @agentclientprotocol/codex-acp`）、`pi`（`npx -y pi-acp`）。模板安装后默认未启用，管理员按本机 CLI/凭据/沙箱配置后启用；启用 DOCKER 时必须填写包含外部 Agent CLI 的镜像。
- **运行**：会话可传 `externalRuntimeId` 绑定连接器（与 `agentProfileId` 互斥）；`runs`/`sessions` 记录 `agent_kind=EXTERNAL` 与 `external_runtime_id`。运行时 `ChatService` 通过可选 `ExternalAgentProvider` 启动连接器：每个 Run 建立独立会话工作区并复制上传附件，按历史消息拼装 prompt，经 ACP stdio 与外部 Agent 通信；`session/update` 文本映射为 `message.delta`/最终消息，`tool_call` 映射为 `tool.started`/`tool.finished` 卡片；`session/request_permission` 按权限档自动答复（`READ_ONLY` 仅读类，`WORKSPACE_WRITE` 允许读/改/删/移动，`FULL_AUTO` 全允许）。外部 Run 不使用工作台技能与工具确认卡，权限边界由权限档 + 沙箱兜底。
- **沙箱**：LOCAL 为受信任本机进程（独立工作区、仅注入 PATH/HOME/LANG + 连接器 env、取消杀进程树）；DOCKER 为推荐生产方式（`--rm -i`、只挂载工作区到 `/workspace`、`--cap-drop ALL`、`no-new-privileges`、CPU/内存/PID 限制、仅通过 `-e KEY` 注入连接器 env、网络由 `PLUGENTO_EXTERNAL_DOCKER_NETWORK` 控制默认 `bridge`）。超时默认 600 秒。
- **工作台**：`/api/v1/agents` 返回 `AgentCatalogItem`（`kind=NATIVE/EXTERNAL`）；外部 Agent 显示「外部」标签，顶栏展示权限档/沙箱，隐藏技能选择并提示由连接器独立执行；消息、工具卡片、SSE、Run 记录与追踪沿用统一外壳。
- **管理端**：智能体分组下按开关显示「外部 Agent」页：连接器列表（名称、运行方式、权限档、命令/镜像、状态、编辑/删除）+ 模板市场卡片；审计动作 `external.install/create/update/delete`。

## 7. 约束与后续方向

- 不删除仍被会话/运行引用的 Agent 时，运行期回退默认 Agent，不阻断历史读取。
- 模板为代码内置常量；后续“市场”扩展（远程仓库、安装来源签名、技能依赖工具校验）需另立 ADR。
- 外部 Agent 暂不写回工作区生成的产物文件到工作台 Artifacts 列表，也不做多轮 ACP 会话恢复（每次 Run 基于会话历史重新建 ACP 会话）；后续可按连接器能力声明补齐。
- 技能只影响提示词，不授予工具权限；工具权限仍由插件信任等级 + PolicyProvider 决定。
