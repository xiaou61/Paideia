# 02 · 领域与数据模型

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19

## 1. 数据表总览（25 张 MySQL + 6 张 Gateway SQLite）

MySQL 8，InnoDB，utf8mb4_0900_ai_ci；时间列 `DATETIME(3)`，JDBC 统一 UTC。独立 Go 服务 `gateway/` 使用本地 SQLite（`gateway.db`，WAL），不与业务库共享连接。

### 1.1 账号与工作区（`plugento-account`，6 张）

| 表 | 关键列 | 说明 |
| --- | --- | --- |
| `users` | id, username(唯一), password_hash(BCrypt), display_name, status(ACTIVE), created_at, updated_at | 用户 |
| `workspaces` | id, name, created_at, updated_at | 工作区 |
| `memberships` | id, workspace_id, user_id, role(ADMIN/MEMBER), created_at | 成员关系与角色 |
| `auth_sessions` | id, user_id, workspace_id, token_hash(唯一，SHA-256), created_at, last_seen_at, expires_at, revoked_at, ip, user_agent；索引 `(user_id)`、`(expires_at)` | 服务端不透明会话；Cookie 只保存随机令牌，库中只存哈希；`revoked_at` 即时吊销，`last_seen_at` 用于滑动空闲超时 |
| `refresh_tokens` | id, user_id, token_hash(SHA-256), family_id, expires_at, revoked_at, created_at | 旧版 refresh token 哈希链（已废弃，不再读写；保留表兼容历史数据） |
| `workspace_settings` | workspace_id, settings_json, updated_at | 工作区配置预留表 |

### 1.2 内核业务与扩展（`plugento-kernel`，14 张）

| 表 | 关键列 | 说明 |
| --- | --- | --- |
| `llm_profiles` | id, workspace_id, name, provider_kind, base_url, model, context_window(默认 128000，范围 1024~10000000), api_key_enc, is_default, enabled, created_at, updated_at | 模型 Profile；API Key 用 `SecretBox` AES-256-GCM 加密（`enc:v1:`），接口只返回 `hasApiKey`；`context_window` 为上下文窗口 tokens（简单配置，高级模型路由走扩展插件） |
| `usage_records` | id, workspace_id, run_id, model, prompt_tokens, completion_tokens, latency_ms, created_at | 每次模型调用用量 |
| `files` | id, workspace_id, session_id, run_id, kind(UPLOAD/ARTIFACT), name, mime_type, size, storage_key, created_at | 上传文件与产出文件；`storage_key` 唯一路径 |
| `extension_installations` | id, workspace_id, extension_id, kind, version, trust_level, enabled, runtime_state, installed_by, last_error, created_at, updated_at | 工作区扩展安装/启停状态 |
| `extension_install_versions` | id, installation_id, version, manifest_json, package_path, active, installed_at | zip 安装版本归档与回滚（`package_path` 位于 `.versions` 下） |
| `extension_configs` | id, installation_id, config_key, value_enc, is_secret, updated_at；唯一键 `(installation_id, config_key)` | 扩展配置；secret 字段加密存储 |
| `capability_bindings` | id, workspace_id, slot, extension_id, config_json, priority, enabled, created_at | 槽位绑定记录（当前运行时以 `SlotRegistry` 为准并同步落库） |
| `agent_profiles` | id, workspace_id, name, icon(emoji 或上传 URL，VARCHAR 255), description, category(默认 '通用'), runtime_kind(默认 'NATIVE'，或运行底座 key 如 `claude-code`/`codex`/`pi`), system_prompt, model_profile_id, skill_keys_json, is_default, enabled, created_at, updated_at | 多 Agent 配置；`runtime_kind` 选择运行底座（NATIVE 走内置 Harness，其余由可选模块执行）；`skill_keys_json` 存技能组合 |
| `skills` | id, workspace_id, skill_key, name, description, prompt_md, enabled, created_at；唯一键 `(workspace_id, skill_key)` | 工作区自定义技能；与插件技能合并展示 |
| `sessions` | id, workspace_id, user_id, agent_profile_id, agent_kind(运行时底座 kind，如 NATIVE / claude-code), external_runtime_id(旧字段，兼容保留未使用), title, created_at, updated_at | 会话；绑定 AgentProfile；`agent_kind` 记录创建时的运行底座；按 `updated_at DESC, id DESC` 排序 |
| `messages` | id, session_id, role(USER/ASSISTANT/SYSTEM), content, run_id, created_at | 对话消息 |
| `runs` | id, session_id, agent_profile_id, agent_kind, external_runtime_id(旧字段), status, skill_key, error_code, error_message, prompt_tokens, completion_tokens, started_at, finished_at | Run 状态机与汇总（业务库强一致）；`agent_kind` 为运行底座 kind，非 NATIVE 时由外部 Agent 模块执行 |
| `run_steps` | id, run_id, seq, type, tool_name, request_json, response_json, status, error_message, started_at, finished_at | 旧步骤表（兼容历史数据；新 Run 步骤写入 Trace 库，管理端无 Trace 数据时回退读取） |
| `event_outbox` | id, event_type, payload_json, status, created_at, processed_at | 事件 outbox 预留表 |

### 1.3 审计（`plugento-kernel`，1 张）

`audit_logs`：id, workspace_id（`0` 表示全局认证事件）, actor_id, actor_username, actor_display_name, actor_role, action, description, http_method, path, request_json, changes_json, target_type, target_id, status_code, success, error_message, ip, user_agent, created_at；索引 `(workspace_id, created_at)`、`(workspace_id, actor_id)`、`(workspace_id, action)`。`request_json`/`changes_json` 存脱敏后内容。

### 1.4 运行追踪（`plugento-kernel` TraceJdbc，3 张）

| 表 | 关键列 | 说明 |
| --- | --- | --- |
| `trace_runs` | id, workspace_id, run_id(唯一), session_id, trace_id, status, model, prompt_tokens, completion_tokens, duration_ms, error_code, error_message, started_at, finished_at, created_at, updated_at | Run 摘要（UPSERT），保留 90 天 |
| `trace_spans` | id, workspace_id, run_id(可空，支持 OTLP), session_id, trace_id, span_id(唯一), parent_span_id, seq, type, name, status, model, tool_name, prompt_tokens, completion_tokens, started_at, finished_at, duration_ms, error_message, request_summary, response_summary, attributes_json, created_at；索引 `(run_id, seq)`、`(workspace_id, created_at)`、`(trace_id)` | 步骤/span；`request_summary/response_summary/attributes_json` 在 7 天后清空，行 30 天后删除 |
| `trace_events` | id, event_id(唯一), workspace_id, run_id(可空), trace_id, span_id, seq, type, name, status, payload_json, created_at；索引 `(run_id, seq)`、`(workspace_id, created_at)` | 运行事件（run.started、confirmation.*、run.finished 等），7 天后删除 |

### 1.5 外部 Agent（`plugento-external-agent`，1 张；模块默认关闭）

| 表 | 关键列 | 说明 |
| --- | --- | --- |
| `agent_runtimes` | id, workspace_id, runtime_key(同工作区唯一), name, icon, category, description, protocol(ACP), command_json, env_json, secret_env_enc, sandbox_mode(默认 DOCKER；LOCAL 仅供内部/测试), sandbox_image, permission_mode(READ_ONLY/WORKSPACE_WRITE/FULL_AUTO), enabled, created_at, updated_at；唯一键 `(workspace_id, runtime_key)` | 外部 Agent **运行底座**定义；模块开启后按工作区自动补齐 `claude-code`/`codex`/`pi`（默认启用、Docker 沙箱、默认镜像 `node:22-bookworm-slim`）；`secret_env_enc` 用 `SecretBox` 加密，接口只返回 `secretKeys` 名称 |

### 1.6 模型路由网关（`gateway/` 独立 SQLite，6 张）

| 表 | 关键列 | 说明 |
| --- | --- | --- |
| `providers` | id, name, kind(默认 openai), base_url, timeout_seconds(默认 120), enabled, created_at, updated_at | 上游 Provider（OpenAI 兼容地址，指向 `/v1` 根） |
| `provider_keys` | id, provider_id(FK CASCADE), name, api_key_enc(AES-256-GCM), key_prefix, weight, enabled, cooldown_until, last_error, created_at, updated_at | 上游 Key 池；接口只返回 `keyPrefix`/`hasApiKey`；运行时冷却状态在内存 keyHealth 并叠加展示 |
| `models` | id, alias(唯一), context_window(默认 128000), enabled, created_at, updated_at | 对客户端暴露的模型别名与上下文窗口 |
| `model_routes` | id, model_id(FK CASCADE), provider_id(FK CASCADE), upstream_model, priority(数字越小越先，默认 100), weight, enabled | 别名到 Provider/上游模型的路由行；失败按优先级与 Key 权重自动回退 |
| `client_keys` | id, name, key_hash(唯一，SHA-256), key_prefix, allowed_models_json, enabled, created_at, updated_at | 虚拟客户端 Key（`sk-plg-...`），明文仅创建时返回一次；`allowed_models_json` 为空表示全部模型 |
| `request_logs` | id(请求 ID), ts, path, client_name, client_key_id, requested_model, provider_id, provider_name, key_id, key_name, upstream_model, status(COMPLETED/FAILED), http_status, error, prompt_tokens, completion_tokens, cached_tokens, ttft_ms, duration_ms, speed_tps, reroutes, stream, breakdown_json, route_trace_json；索引 `(ts DESC)` | 异步写入的请求日志；`breakdown_json` 保存上下文分块，`route_trace_json` 保存每次尝试的 Provider/Key/结果/耗时 |

## 2. 实体关系

```
workspaces 1 ── N memberships N ── 1 users
users 1 ── N auth_sessions（会话，按 token_hash 查找）
workspaces 1 ── N llm_profiles / skills / agent_profiles / files / extension_installations / capability_bindings / agent_runtimes
agent_profiles 1 ── N sessions (agent_profile_id 可空→默认 Agent 回退)
agent_profiles.runtime_kind ──► agent_runtimes.runtime_key（非 NATIVE 时选择外部运行底座）
agent_runtimes 1 ── N agent_profiles (runtime_kind=runtime_key)
sessions 1 ── N messages
sessions 1 ── N runs ── N run_steps (旧) / trace_spans / trace_events / usage_records
extension_installations 1 ── N extension_install_versions / extension_configs
runs 1 ── 1 trace_runs；run_id 关联 audit_logs(target_type='run')
```

## 3. 状态机

### 3.1 Run 状态

`PENDING → RUNNING → COMPLETED | FAILED | CANCELLED`；工具需要确认时 `RUNNING → WAITING_CONFIRMATION → RUNNING`（同意）或继续流程；取消/超时 → `CANCELLED`。Run 终态后不可再变更；取消接口幂等。

### 3.2 步骤 / Span 状态

- `RUNNING` → `SUCCESS` / `FAILED` / `DENIED`（用户拒绝）/ `CANCELLED`；
- OTLP 映射状态：status code 1 → `SUCCESS`，2 → `FAILED`，0/其他 → `UNSET`；
- 采样：非 `SUCCESS` span 始终保留，健康成功 span 按 `trace_id` 哈希采样。

### 3.3 扩展与版本

- 本地目录插件启动扫描注册（`plugins/` + `install-dir`）；zip 安装先解压校验 manifest → 写入 `.versions/<id>/<safeVersion>-<millis>` 归档 → 覆盖运行目录 → 注册工具 → 更新 `extension_installations` → `extension_install_versions` clearActive + insert active。
- 回滚校验版本包位于 `.versions` 且 manifest id 匹配 → 覆盖运行目录 → 更新版本与 active 记录；禁止路径逃逸。
- 启停：`extension_installations.enabled` + `ToolRegistry.setEnabled`。

### 3.4 会话（`auth_sessions`）

登录生成 32 字节随机会话令牌并 `Set-Cookie`（HttpOnly/SameSite=Lax），数据库仅存 SHA-256 哈希；每次请求按哈希查会话：不存在/已吊销/超过 `expires_at`/`last_seen_at + sessionIdleTtl` 早于当前时间 → 401（空闲过期时补写 `revoked_at`），有效时每 60s 节流更新 `last_seen_at` 并实时加载成员角色。登出、删除成员时写 `revoked_at` 立即失效。旧版 `refresh_tokens` 表保留但不再写入。

### 3.5 外部 Agent 运行

运行底座非 `NATIVE` 的 Agent 所发起的 Run 复用相同状态机：`PENDING → RUNNING → COMPLETED | FAILED | CANCELLED`；`WAITING_CONFIRMATION` 不用于外部底座（ACP 权限请求按底座 `permission_mode` 自动答复，边界由 Docker 沙箱兜底）。取消/超时时终止外部进程树并 `docker rm -f` 容器。

### 3.6 保留与清理

| 数据 | 策略 |
| --- | --- |
| `trace_events` | 7 天后删除（`raw-retention-days`） |
| `trace_spans` | 7 天后清空 `request_summary/response_summary/attributes_json`；30 天后删除行（`span-retention-days`） |
| `trace_runs` | 90 天后删除（`run-retention-days`） |
| 清理调度 | 默认每 30 分钟执行一次（`cleanup-interval-minutes`） |
| `audit_logs` | 当前不自动清理（长期保留，后续如需归档另行定义） |
| 业务 `runs/messages/files` 等 | 由业务删除接口或运维归档处理 |

## 4. 迁移规则

- Flyway 脚本位于 `backend/plugento-app/src/main/resources/db/migration/`，文件名使用 14 位时间戳 `VyyyyMMddHHmmss__desc.sql`（`MigrationVersionFormatTest` 校验）。
- 已应用迁移禁止修改，只能新增增量迁移；`ALTER TABLE` 需兼容已有生产数据。
- 当前迁移：
  1. `V20261218161000__init_schema.sql` — 19 张基础表
  2. `V20261218180000__audit_logs.sql` — `audit_logs`
  3. `V20261219120000__agent_market.sql` — `agent_profiles.category`
  4. `V20261219160000__agent_icon.sql` — `agent_profiles.icon` 放宽到 VARCHAR(255)
  5. `V20261219180000__audit_details.sql` — `audit_logs.request_json/changes_json`
  6. `V20261219200000__trace_store.sql` — `trace_runs/trace_spans/trace_events`
  7. `V20261219213000__external_agents.sql` — `agent_runtimes`；`sessions`/`runs` 增加 `agent_kind`、`external_runtime_id`
  8. `V20261219220000__agent_runtime_kind.sql` — `agent_profiles.runtime_kind`（默认 `NATIVE`）
  9. `V20261219230000__widen_agent_kind.sql` — `sessions.agent_kind`/`runs.agent_kind` 放宽到 VARCHAR(64)
- 测试 profile 加载 `db/devdata`（workspace 1 + admin 种子账号）；生产不加载 devdata，由部署脚本初始化管理员。
- Trace 库 MVP 默认与业务库同实例、独立 Hikari 连接池；若配置独立 `PLUGENTO_TRACE_DB_URL`，需在目标库执行同等 trace 表迁移。
