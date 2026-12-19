# 03 · API 规格

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19
> 基础前缀：`/api/v1`（OTLP 例外：`POST /v1/traces` 与 gRPC 4317）

## 1. 通用约定

- **认证**：除公开端点（`POST /api/v1/auth/login`、`/refresh`、`/logout`、`GET /api/v1/agent-icons/{fileName}`、`POST /v1/traces`）外，均需 `Authorization: Bearer <accessToken>`。
- **管理员路径**：`/api/v1/extensions/**`、`/api/v1/slots/**`、`/api/v1/llm-profiles/**`、`/api/v1/agent-profiles/**`、`/api/v1/members/**`、`/api/v1/admin/**`；非 ADMIN 返回 403。
- **统一分页**：查询参数 `page`（默认 1）、`size`（默认 10，最大 100）；响应：
  ```json
  { "items": [], "total": 0, "page": 1, "size": 10 }
  ```
- **错误格式**：`{ "error": "中文错误信息" }`；400 参数/业务校验，401 未登录/令牌无效，403 无权限，404 资源不存在。
- **审计**：带 `@AuditAction` 的写接口在请求结束后由 `AuditLogInterceptor` 写入 `audit_logs`，含脱敏 `request_json` 与服务层 before/after `changes_json`；登录/刷新/退出由 `AuthController` 手动记录。
- **SSE**：`GET /api/v1/runs/{runId}/events?afterSeq=0`，`text/event-stream`，事件 `event:<type>` + `data:<json>`，收到 `run.finished` 结束。事件类型：`run.started`、`message.delta`、`message.done`、`tool.started`、`tool.finished`、`confirmation.required`、`artifact.created`、`error`、`run.finished`。

## 2. 认证 `/api/v1/auth`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| POST | `/login` | 公开 | `{username,password}` → `{accessToken,refreshToken,expiresInSeconds,user}`；成功记 `auth.login`，失败记 `auth.login.failed`（`workspace_id=0`，密码脱敏） |
| POST | `/refresh` | 公开 | `{refreshToken}` 轮换；成功 `auth.refresh`，失败 `auth.refresh.failed`；旧 token 重用吊销 family |
| POST | `/logout` | 公开（可选 Bearer） | 撤销 refresh token（若提供）；记 `auth.logout`（有 Bearer 时记录操作者） |
| GET | `/me` | 登录 | 当前用户 `UserView(id,username,displayName,role,workspaceId)` |

## 3. 工作台接口

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/v1/capabilities` | 登录 | `CapabilitiesView{capabilities:string[], modules:[{id,name,description,capabilities,adminMenus}]}`：已启用可选模块贡献的能力与模块清单，前端据此渲染菜单/入口 |
| GET | `/api/v1/agents` | 登录 | Agent 目录：`AgentCatalogItem[]`（`id,kind(NATIVE/EXTERNAL),runtimeKind,name,description,systemPrompt,modelProfileId,isDefault,enabled,icon,category,skillKeys,…`）；`runtimeKind=NATIVE` 的 Agent 为 `kind=NATIVE`，选择外部运行底座的 Agent 为 `kind=EXTERNAL` 且携带 `runtimeKind`（如 `claude-code`） |
| GET | `/api/v1/skills` | 登录 | 合并插件技能与已启用自定义技能（`SkillView(key,name,description)`） |
| POST | `/api/v1/sessions` | 登录 | `{title?, agentProfileId?}` → `SessionView(…,agentProfileId,agentKind)`；缺省用默认 Agent；若所选 Agent 的 `runtimeKind` 非 `NATIVE`，对应运行底座未启用/不存在返回 400；`agentKind` 记录运行时底座 kind |
| GET | `/api/v1/sessions?page=&size=` | 登录 | 当前用户会话分页 `PageResult<SessionView>`（按 updated_at desc） |
| GET | `/api/v1/sessions/{sessionId}` | 登录/所有者 | `SessionDetail(session, messages[])` |
| DELETE | `/api/v1/sessions/{sessionId}` | 登录/所有者 | 204 |
| POST | `/api/v1/sessions/{sessionId}/runs` | 登录/所有者 | `{content, attachmentIds[], skillKey?}` → `RunView`；审计 `run.start`（targetId=runId）。非 NATIVE 运行底座的 Agent 忽略 `skillKey`：附件复制到会话工作区，在 Docker 云端沙箱中运行对应底座的 ACP 会话 |
| GET | `/api/v1/runs/{runId}` | 登录/所有者 | Run 状态、tokens、错误、时间 |
| POST | `/api/v1/runs/{runId}/confirm` | 登录/所有者 | `{stepId, approve}` 幂等；审计 `run.confirm` |
| POST | `/api/v1/runs/{runId}/cancel` | 登录/所有者 | 取消运行；审计 `run.cancel` |
| GET | `/api/v1/runs/{runId}/events?afterSeq=` | 登录/所有者 | SSE 事件流 |
| POST | `/api/v1/files` | 登录 | multipart `file` 上传；审计 `file.upload`；返回 `FileView` |
| GET | `/api/v1/files/{fileId}/content` | 登录/所有者 | 下载文件内容 |

## 4. 管理端接口

### 4.1 扩展与槽位

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/v1/extensions?page=&size=` | 扩展分页列表（`ExtensionView`）；`enabled` 修改审计 `extension.update` |
| PATCH | `/api/v1/extensions/{extensionId}` | `{enabled}` 启停 |
| POST | `/api/v1/extensions/install` | multipart zip（≤20MB）；审计 `extension.install`；归档版本 |
| GET | `/api/v1/extensions/{extensionId}/config` | 配置 schema + 普通值回显 + `configuredSecrets`（secret 不回显） |
| PUT | `/api/v1/extensions/{extensionId}/config` | `{values:{key:value}}`；secret 留空保持；审计 `extension.config.update`；保存后重置插件连接使新 env 生效 |
| GET | `/api/v1/extensions/{extensionId}/logs?tail=200` | 运行状态/连接状态/lastError/stderr 环形日志（≤500 行） |
| GET | `/api/v1/extensions/{extensionId}/health` | 扩展健康状态 |
| GET | `/api/v1/extensions/{extensionId}/versions` | 版本历史 |
| POST | `/api/v1/extensions/{extensionId}/versions/{version}/rollback` | 回滚；审计 `extension.rollback` |
| GET | `/api/v1/slots` | 14 槽位列表：`slot,label,description,currentExtensionId,options[{extensionId,name}]` |
| PUT | `/api/v1/slots/{slot}/binding` | `{extensionId}` 切换绑定；审计 `slot.bind` |

### 4.2 模型、Agent、技能、成员

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET/POST/PATCH/DELETE | `/api/v1/llm-profiles`（`/{id}`） | 模型 Profile CRUD；字段 `name/providerKind/baseUrl/model/contextWindow/apiKey/isDefault/enabled`，`contextWindow` 默认 128000、范围 1024~10000000（越界 400）；`apiKey` 加密、不回显；审计 `llm.create/update/delete` |
| POST | `/api/v1/llm-profiles/models` | `{baseUrl, apiKey}` → `string[]`：服务端请求 `{baseUrl}/models`（Bearer apiKey）解析 `data[].id` 并排序，供管理端「获取模型」弹窗选择；审计 `llm.models.fetch`（审计请求体中 apiKey 自动脱敏） |
| GET | `/api/v1/agent-profiles?page=&size=` | 工作区 Agent 分页 |
| GET | `/api/v1/agent-profiles/templates` | 5 个 Agent 模板（`AgentTemplate`） |
| POST | `/api/v1/agent-profiles/templates/{templateKey}/install` | 安装模板（重名报错）；审计 `agent.create` |
| POST/PATCH/DELETE | `/api/v1/agent-profiles`（`/{id}`） | Agent CRUD（icon/category/runtimeKind/skillKeys/isDefault/enabled）；`runtimeKind` 默认 `NATIVE`，可填运行底座 key（需为已启用底座）；非 `NATIVE` 时 `systemPrompt` 可为空；审计 `agent.create/update/delete` |
| POST | `/api/v1/agent-profiles/icon` | multipart 图标（PNG/JPG/WebP/GIF ≤1MB，magic 校验）→ `{url:"/api/v1/agent-icons/<uuid>.<ext>"}`；审计 `agent.icon.upload` |
| GET | `/api/v1/agent-icons/{fileName}` | 公开缓存读取图标（`Cache-Control` 1 年 + `nosniff`） |
| GET | `/api/v1/admin/skills?page=&size=` | 合并插件+自定义技能分页 |
| GET | `/api/v1/admin/skills/templates` | 5 个技能模板及 installed 状态 |
| POST | `/api/v1/admin/skills/templates/{key}/install` | 安装技能模板；审计 `skill.create` |
| POST/PATCH/DELETE | `/api/v1/admin/skills`（`/{id}`） | 自定义技能 CRUD；审计 `skill.create/update/delete` |
| GET | `/api/v1/members?page=&size=` | 成员分页 |
| POST | `/api/v1/members` | `{username,password(≥8),displayName,role}`；审计 `member.create` |
| DELETE | `/api/v1/members/{userId}` | 移除成员；审计 `member.delete` |

### 4.3 运行治理与日志

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/v1/admin/runs?page=&size=&status=&sessionId=` | 运行记录分页 |
| GET | `/api/v1/admin/runs/{runId}/steps` | 步骤时间线（优先 Trace spans，兼容旧 `run_steps`） |
| GET | `/api/v1/admin/runs/{runId}/trace` | `RunTraceView{traceId,run,steps,events,auditLogs}` |
| GET | `/api/v1/admin/usage?page=&size=` | 用量明细分页 |
| GET | `/api/v1/admin/usage/summary` | `{requests,promptTokens,completionTokens,avgLatencyMs}` |
| GET | `/api/v1/admin/audit-logs?page=&size=&keyword=&action=&success=` | 操作日志分页（含 `workspace_id=0` 全局认证事件），keyword 模糊匹配操作人/描述/动作/路径/targetId |

### 4.4 外部 Agent（可选模块，默认关闭）

模块关闭时不注册 `PlatformModule`/`AgentExecutionPort`/`AgentCatalogContributor`，能力清单不含 `external-agents`，`/api/v1/admin/external-agents/**` 统一返回 404，管理端不显示「外部 Agent」菜单，`/api/v1/agents` 仅返回自建 Agent。前端由 `GET /api/v1/capabilities` 驱动，不再探测 404。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/v1/admin/external-agents/status` | `{enabled:true, sandboxModes:["LOCAL","DOCKER"], permissionModes, defaultSandboxMode, dockerNetwork}` |
| GET | `/api/v1/admin/external-agents/templates` | 3 个连接器模板：`claude-code`、`codex`、`pi`（含默认 ACP 启动命令） |
| POST | `/api/v1/admin/external-agents/templates/{templateKey}/install` | 安装模板（同 Key 报错；默认未启用）；审计 `external.install` |
| GET | `/api/v1/admin/external-agents?page=&size=` | 连接器分页；`secretEnv` 不回显，仅返回 `secretKeys` |
| POST | `/api/v1/admin/external-agents` | 新增连接器 `{runtimeKey,name,icon,category,description,protocol,command[],sandboxMode,sandboxImage,permissionMode,env,secretEnv,enabled}`；审计 `external.create` |
| PATCH | `/api/v1/admin/external-agents/{id}` | 修改连接器（`secretEnv` 非空项合并更新，空值保持原密钥）；启用 DOCKER 时必须配置 `sandboxImage`；审计 `external.update` |
| DELETE | `/api/v1/admin/external-agents/{id}` | 删除连接器；审计 `external.delete` |

## 5. OTLP 接入（对外）

| 协议 | 路径/端口 | Content-Type | 鉴权 |
| --- | --- | --- | --- |
| OTLP/HTTP JSON | `POST /v1/traces` | `application/json` | `Authorization: Bearer <key>` 或 `x-api-key: <key>`（`PLUGENTO_TRACE_OTLP_API_KEY`） |
| OTLP/HTTP Protobuf | `POST /v1/traces` | `application/x-protobuf` | 同上 |
| OTLP/gRPC | `TraceService.export`，端口 `PLUGENTO_TRACE_OTLP_GRPC_PORT`（默认 4317，0 关闭） | Protobuf | gRPC metadata `authorization` / `x-api-key` |

- 映射：`resourceSpans/scopeSpans/spans`（JSON）或 `ExportTraceServiceRequest`（Protobuf）→ `TraceRecorder.Span`，type=`OTLP_SPAN`；
- 属性：`gen_ai.tool.name` → `tool_name`；`gen_ai.request.model` → `model`；`gen_ai.usage.input_tokens|prompt_tokens` / `output_tokens|completion_tokens`；`plugento.workspace_id`（默认配置）、`plugento.run_id`、`plugento.session_id`；
- 鉴权失败返回 HTTP 401 / gRPC `UNAUTHENTICATED`；无 API Key 配置时默认不鉴权（生产必须配置）；
- 响应：JSON `{}`；Protobuf 空 `ExportTraceServiceResponse`。

## 6. 审计动作清单

`auth.login`、`auth.login.failed`、`auth.refresh`、`auth.refresh.failed`、`auth.logout`、`extension.update`、`extension.install`、`extension.config.update`、`extension.rollback`、`slot.bind`、`llm.create`、`llm.update`、`llm.delete`、`llm.models.fetch`、`agent.create`、`agent.update`、`agent.delete`、`agent.icon.upload`、`member.create`、`member.delete`、`session.create`、`session.delete`、`run.start`、`run.confirm`、`run.cancel`、`file.upload`、`skill.create`、`skill.update`、`skill.delete`、`external.install`、`external.create`、`external.update`、`external.delete`。

## 7. 错误与审计注意点

- 不记录请求体中的密码/令牌/密钥：`AuditRequestCachingFilter` 仅缓存 JSON（64KB 上限），`WebAuditSupport` 对敏感键统一替换 `******`（字符串截断 400、整体 JSON 截断 4000）。
- 审计写入失败只打 warn，不影响业务请求；创建类接口可通过请求属性 `plugento.audit.targetId` 指定目标 ID（`run.start` 已使用）。
- OTLP 端点 `/v1/traces` 与 `/api/v1/**` 的认证机制独立；生产通过 nginx 将 `/v1/traces` 反代到后端。
- 外部 Agent 的 `secretEnv` 在审计请求体中被 `WebAuditSupport` 脱敏，响应只含 `secretKeys`；`command`/`env` 属于管理员配置的可信运行参数。
