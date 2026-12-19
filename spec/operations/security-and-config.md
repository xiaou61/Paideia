# 08 · 安全与配置

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19

## 1. 公开仓库红线（最高优先级）

Plugento 是公开仓库。**任何被 Git 跟踪的文件**（源码、配置、文档、`spec/`、`.agent/` 工件、提交信息、Issue/PR 正文）都不得包含：

- 真实服务器 IP/域名/端口、SSH 账号、密码、管理员口令；
- 数据库连接串或账号密码、Redis 地址或密码；
- API Key、Token、JWT secret、加密密钥、私钥/证书、OTLP key；
- 任何真实环境的 `.env` 内容。

允许写入的只有**环境变量名**、**占位符/示例值**（如 `example.invalid`）以及测试专用的假密钥（位于 `application-test.yml`，明确标注不可复用）。

### 1.1 本地敏感配置位置（全部被 `.gitignore` 忽略，禁止提交）

| 文件/目录 | 用途 |
| --- | --- |
| `.env`、`.env.*`（`.env.example` 除外）、`*.local`、`*.local.*` | 本地环境变量 |
| `application-local.yml` / `application-secret.yml` 等 | 本地 Spring profile |
| `.secrets/`、`secrets/`、`*.pem`、`*.key`、`*.p12`、`*.jks` | 密钥材料 |
| `backend/config/test-db.local.env` | 测试数据库连接（`PLUGENTO_TEST_DB_*`） |
| `.openidea/`、`.openviking/`、`.codegraph/`、`.tmp-*` | 本地工具/临时目录 |

服务器上的生产配置（如 systemd `EnvironmentFile`）只存在服务器本机并设 `600` 权限，不入库、不写进文档。

### 1.2 提交前自检

- `git status` 确认未误加忽略文件；`git diff --cached` 人工过一遍新增文本。
- 搜索疑似敏感内容（不要把真实值写进搜索表达式）：IP 字面量、`password=`、`secret=`、`jdbc:mysql://` 非 localhost、`Authorization: Bearer` 后跟真实 token、私钥头等。
- 文档中引用密钥一律写环境变量名（如 `PLUGENTO_TRACE_OTLP_API_KEY`）。

## 2. 认证与授权

| 项 | 实现 |
| --- | --- |
| 密码 | BCrypt 哈希存储（`users.password_hash`），接口永不返回 |
| 浏览器会话 | 服务端不透明随机会话（32 字节随机 Base64URL），数据库 `auth_sessions` 仅存 SHA-256 哈希；通过 `Set-Cookie: plugento_session=...; HttpOnly; SameSite=Lax; Path=/` 下发（HTTPS 时 `PLUGENTO_AUTH_COOKIE_SECURE=true` 加 `Secure`）；前端不保存、不发送任何 Token（见 [ADR-0017](../adr/ADR-0017-opaque-session-cookie-auth.md)） |
| 会话生命周期 | 滑动空闲超时 `PLUGENTO_AUTH_SESSION_IDLE_TTL`（默认 `12h`）+ 绝对上限 `PLUGENTO_AUTH_SESSION_MAX_TTL`（默认 `7d`）；每次请求校验未吊销/未过期并实时加载成员角色；活跃时每 60s 节流更新 `last_seen_at`；登出/删除成员即时吊销（`revoked_at`） |
| CSRF 防护 | Cookie `SameSite=Lax` + 非 GET/HEAD 的 `/api/v1/**` 校验 `Sec-Fetch-Site`（仅允许 `same-origin`/`none`）与 `Origin`/`Referer` 同源（或命中 `plugento.web.allowed-origins` 开发源），跨站返回 403；HTTPS 反代需设置 `Host`、`X-Forwarded-Proto`、`X-Forwarded-Host`，后端 `server.forward-headers-strategy=framework` 才能正确识别同源并避免 Spring CORS 误判 |
| 角色 | `ADMIN` / `MEMBER`；`AuthFilter` 对管理员路径（`/api/v1/extensions/**`、`/slots/**`、`/llm-profiles/**`、`/agent-profiles/**`、`/members/**`、`/admin/**`）校验 `ADMIN`，否则 403 |
| 公开端点 | `POST /api/v1/auth/login`、`POST /api/v1/auth/logout`；`GET /api/v1/agent-icons/{fileName}`；非 `/api/v1/` 路径（如 OTLP `/v1/traces` 由自身 key 校验）不经 `AuthFilter` |
| 会话归属 | 会话/Run/文件接口校验当前用户为所有者；跨工作区不可见 |
| CORS | `plugento.web.allowed-origins`（默认仅 `http://localhost:5173`、`http://localhost:5174` 开发端口）；生产同源经 nginx，不放开 `*` |
| 管理端点 | 仅暴露 `health,info`，`health` 不显示细节 |

## 3. 加密存储

`SecretBox`（`plugento-kernel`）：

- 算法：AES-256-GCM；密钥 = `SHA-256(PLUGENTO_SECRET_KEY)`；每条密文随机 12 字节 IV + 128-bit tag；存储格式 `enc:v1:<base64(iv||ciphertext||tag)>`。
- 未配置 `PLUGENTO_SECRET_KEY` 时加解密抛错，**生产必须配置**；更换该密钥会导致既有密文不可解，需先迁移重加密。
- 加密字段：`llm_profiles.api_key_enc`、`extension_configs.value_enc`（`is_secret=true` 的配置）、`agent_runtimes.secret_env_enc`（运行底座的密钥环境变量 JSON）。
- 接口只回显 `hasApiKey`/`configuredSecrets`，不回显明文；审计与日志中同样不出现明文。

## 4. 输入与边界防护

- **审计脱敏**：`WebAuditSupport` 对敏感键递归替换 `******`，并截断长字符串/JSON（见 [operations/audit-and-tracing.md](audit-and-tracing.md)）。
- **文件上传**：工作台附件经 `files` 表登记并由 `FileStorage` 落盘；下载按 id 鉴权，不暴露任意路径。
- **Agent 图标**：≤1MB，magic number 校验 PNG/JPG/WebP/GIF；文件名 UUID 生成；读取仅允许安全文件名并返回 `X-Content-Type-Options: nosniff` 与长缓存；图标上传仅管理员。
- **扩展包**：zip ≤20MB；解压前校验条目路径（拒绝绝对路径、`..`、符号链接/越界）；manifest `id` 与目录/安装目标匹配；技能 `file` 不得逃出插件目录；版本归档与回滚同样校验。
- **Artifacts**：插件只能写 `PLUGENTO_ARTIFACT_DIR`；核心校验声明的文件位于该目录内才登记并下发。
- **OTLP**：生产必须设置 `PLUGENTO_TRACE_OTLP_API_KEY`；缺失时接口不鉴权（仅适合本地）；建议在网关层再加限流/仅内网。
- **插件进程**：`McpToolProvider` 子进程当前继承宿主环境变量并追加 `PLUGENTO_ARTIFACT_DIR`、`PLUGENTO_CONFIG_*`；因此后端进程环境必须最小化（只放必要变量）、以低权限账号运行，并避免在插件代码中读取无关宿主变量。
- **外部运行底座**：底座配置仅管理员可读写；`secretEnv` 加密保存且不回显；外部底座统一在 Docker 云端沙箱中执行（`--rm -i`、只挂载工作区到 `/workspace`、`--cap-drop ALL`、`no-new-privileges`、CPU/内存/PID 限制、不继承宿主环境，仅以 `-e KEY` 注入底座 env、网络由 `PLUGENTO_EXTERNAL_DOCKER_NETWORK` 控制默认 `bridge`），取消/超时杀进程树并 `docker rm -f` 容器；工作区按 `ws-<workspaceId>/s-<sessionId>` 隔离并只复制上传附件。LOCAL 模式仅保留给内部/测试（清空宿主环境 + 独立工作区 + 杀进程树），管理端不提供。ACP `session/request_permission` 按 `permissionMode` 自动答复（READ_ONLY 仅读类、WORKSPACE_WRITE 允许读/改/删/移动、FULL_AUTO 全允许），沙箱负责兜底。
- **SQL**：MyBatis 注解 Mapper 全部参数绑定，无字符串拼接；`TraceJdbc` 批量写入同样使用预编译参数。
- **前端**：不保存 Token，会话通过同源 HttpOnly Cookie 自动携带（并清理旧版 localStorage 残留）；插件 iframe 使用 `sandbox="allow-scripts"` 且不注入宿主会话；`plugin-ui/v1` 消息校验来源与版本。

## 5. 配置项（环境变量）

主配置 `backend/plugento-app/src/main/resources/application.yml`；默认值仅适合本地开发，生产用环境变量/服务器 EnvironmentFile 覆盖。标记 🔒 的为敏感项，禁止入库。

### 5.1 服务与数据源

| 环境变量 | 默认 | 说明 |
| --- | --- | --- |
| `PLUGENTO_PORT` | `8080` | HTTP 端口 |
| `PLUGENTO_DB_URL` | 本机 MySQL `plugento` 库 JDBC URL | 业务库（UTC 时区参数） |
| `PLUGENTO_DB_USER` | `plugento` | 业务库用户 |
| `PLUGENTO_DB_PASSWORD` 🔒 | 空 | 业务库密码 |
| `PLUGENTO_AUTH_COOKIE_NAME` | `plugento_session` | 会话 Cookie 名称 |
| `PLUGENTO_AUTH_COOKIE_SECURE` | `false` |  Cookie 增加 `Secure` 属性（生产启用 HTTPS 后设为 `true`） |
| `PLUGENTO_AUTH_SESSION_IDLE_TTL` | `12h` | 会话空闲超时（超过未活动自动吊销） |
| `PLUGENTO_AUTH_SESSION_MAX_TTL` | `7d` | 会话绝对最长有效期（Cookie Max-Age 同步） |
| `PLUGENTO_SECRET_KEY` 🔒 | 空 | `SecretBox` 主密钥（生产必须） |
| `PLUGENTO_FILES_DIR` | `data/files` | 上传/图标文件目录 |
| `PLUGENTO_ARTIFACTS_DIR` | `data/artifacts` | 插件产出目录 |
| `PLUGENTO_EXTENSIONS_DIR` | `plugins` | 本地插件目录 |
| `PLUGENTO_EXTENSIONS_INSTALL_DIR` | `data/extensions` | zip 安装目录（含 `.versions`） |
| `PLUGENTO_ACP_COMMAND` | 空 | 设置后登记 `harness-acp` 可选实现 |
| `PLUGENTO_LLM_BASE_URL` | 空 | 默认模型 Profile 引导值（OpenAI 兼容） |
| `PLUGENTO_LLM_MODEL` | 空 | 默认模型名 |
| `PLUGENTO_LLM_API_KEY` 🔒 | 空 | 默认模型 API Key |

其他 Spring 配置：`plugento.auth.cookie-name/cookie-secure/session-idle-ttl/session-max-ttl`、`plugento.web.allowed-origins`（默认本机 5173/5174）。旧版 `refresh_tokens` 表与 JWT 配置已废弃（`PLUGENTO_AUTH_SECRET` 不再使用）。测试/本地 profile 额外加载 `db/devdata` 种子数据（`application-dev.yml`、`application-test.yml`），生产不加载。

### 5.2 运行追踪

| 环境变量 | 默认 | 说明 |
| --- | --- | --- |
| `PLUGENTO_TRACE_ENABLED` | `true` | 总开关 |
| `PLUGENTO_TRACE_DB_URL` / `_USER` / `_PASSWORD` 🔒 | 回退业务库 | 独立 Trace 库（需先执行 trace 表迁移） |
| `PLUGENTO_TRACE_POOL_SIZE` | `5` | Trace 独立 Hikari 连接池大小 |
| `PLUGENTO_TRACE_REDIS_URL` 🔒 | 空 | 非空启用 Redis Streams；空则内存队列 |
| `PLUGENTO_TRACE_STREAM_KEY` | `plugento:trace:events` | Stream key |
| `PLUGENTO_TRACE_CONSUMER_GROUP` | `plugento-trace-writers` | 消费组 |
| `PLUGENTO_TRACE_CONSUMER_NAME` | `writer-1` | 消费者名（多实例需唯一） |
| `PLUGENTO_TRACE_QUEUE_CAPACITY` | `10000` | 有界队列容量 |
| `PLUGENTO_TRACE_BATCH_SIZE` | `200` | 每批写入条数（≤1000） |
| `PLUGENTO_TRACE_FLUSH_INTERVAL_MS` | `200` | flush 间隔 |
| `PLUGENTO_TRACE_POLL_TIMEOUT_MS` | `200` | Stream 拉取阻塞超时 |
| `PLUGENTO_TRACE_RAW_RETENTION_DAYS` | `7` | 原始摘要/事件保留天数 |
| `PLUGENTO_TRACE_SPAN_RETENTION_DAYS` | `30` | span 行保留天数 |
| `PLUGENTO_TRACE_RUN_RETENTION_DAYS` | `90` | run 摘要保留天数 |
| `PLUGENTO_TRACE_CLEANUP_INTERVAL_MINUTES` | `30` | 清理调度间隔 |
| `PLUGENTO_TRACE_OTLP_API_KEY` 🔒 | 空 | OTLP 鉴权 key（生产必须） |
| `PLUGENTO_TRACE_OTLP_WORKSPACE_ID` | `1` | OTLP 未带 workspace 属性时的归属 |
| `PLUGENTO_TRACE_OTLP_GRPC_PORT` | `4317` | gRPC 监听端口；`0` 关闭 |
| `PLUGENTO_TRACE_SAMPLING_ENABLED` | `true` | 采样开关 |
| `PLUGENTO_TRACE_SAMPLING_RATE` | `0.2` | 健康成功 span 采样率（0~1） |

### 5.3 运行底座 / 外部 Agent（可选模块，默认关闭）

| 环境变量 | 默认 | 说明 |
| --- | --- | --- |
| `PLUGENTO_EXTERNAL_AGENTS_ENABLED` | `false` | 模块总开关；关闭时不注册连接器接口与管理端菜单 |
| `PLUGENTO_EXTERNAL_WORKSPACES_DIR` | `data/external-workspaces` | 外部 Agent 会话工作区根目录 |
| `PLUGENTO_EXTERNAL_DEFAULT_SANDBOX_MODE` | `DOCKER` | 运行底座默认沙箱模式（目前外部底座统一走 Docker 云端沙箱；`LOCAL` 仅供内部/测试使用） |
| `PLUGENTO_EXTERNAL_DEFAULT_DOCKER_IMAGE` | `plugento-agent-runtime:latest` | 自动补齐的内置运行底座默认镜像（定义见 `docker/agent-runtime/`，构建时可用镜像源/ npm 源参数） |
| `PLUGENTO_EXTERNAL_DOCKER_COMMAND` | `docker` | Docker CLI 路径 |
| `PLUGENTO_EXTERNAL_DOCKER_NETWORK` | `bridge` | DOCKER 沙箱网络模式（外部 Agent 调用模型 API 需要网络；离线场景可设 `none`） |
| `PLUGENTO_EXTERNAL_RUN_TIMEOUT_SECONDS` | `600` | 单次外部 Agent 运行超时秒数，超时终止进程/容器 |

### 5.4 模型路由网关（独立 Go 服务 `gateway/`）

| 环境变量 | 默认 | 说明 |
| --- | --- | --- |
| `PLUGENTO_GATEWAY_ADDR` | `:9000` | 网关监听地址；生产建议只监听回环并由 nginx 反代 |
| `PLUGENTO_GATEWAY_DATA_DIR` | `./data` | 数据目录（SQLite `gateway.db`） |
| `PLUGENTO_GATEWAY_SECRET_KEY` 🔒 | 开发默认值（启动告警） | 上游 Provider Key 的 AES-256-GCM 加密密钥；生产必须显式设置随机长密钥 |
| `PLUGENTO_GATEWAY_ADMIN_TOKEN` 🔒 | 空（管理 API 无鉴权，启动告警） | 管理 API 与管理 UI 登录 Token；生产必须设置 |
| `PLUGENTO_GATEWAY_REQUIRE_CLIENT_KEY` | `false` | `true` 时 `/v1/*` 必须携带有效虚拟客户端 Key（`sk-plg-...`）；生产建议 `true` |
| `PLUGENTO_GATEWAY_WEB_DIR` | 空（内嵌 UI） | 可选：使用外置管理 UI 静态目录 |
| `PLUGENTO_GATEWAY_ENABLED`（Plugento 后端） | `false` | 为 `true` 时注册 `GatewayAdminProxyController` 与 `model-gateway` 能力，管理端显示「路由网关」菜单 |
| `PLUGENTO_GATEWAY_URL`（Plugento 后端） | `http://127.0.0.1:9000` | Plugento 后端访问内网 Go 网关管理 API 的基地址 |
| `PLUGENTO_GATEWAY_ADMIN_TOKEN`（Plugento 后端）🔒 | 空 | 与 Go 网关的 `PLUGENTO_GATEWAY_ADMIN_TOKEN` 保持一致；仅 Java 后端代理注入，不下发前端；浏览器只使用现有 Plugento Cookie 会话 |

- 安全约束：上游 Key 只以 `enc:v1:` 密文落库、接口与日志只出现脱敏前缀；客户端虚拟 Key 只存 SHA-256 哈希、明文只在创建响应返回一次；请求日志默认不保存完整请求/响应正文；管理端 Token 通过 `Authorization: Bearer` 或 `X-Admin-Token` 传递；生产环境网关管理 API 只监听回环，8042 反代只暴露 `/v1/*` 与 `/healthz`，管理请求统一经 Plugento 后端代理并校验管理员 Cookie 会话。真实密钥只写在服务器本机 `EnvironmentFile`（如 `/opt/plugento-gateway/gateway.env` 与 `/opt/plugento-app/plugento.env`，权限 600），不入库仓库。

### 5.5 测试专用

| 环境变量 | 说明 |
| --- | --- |
| `PLUGENTO_TEST_DB_URL` / `_USER` / `_PASSWORD` 🔒 | 测试库连接，仅 `scripts/test-db.sh` 从 `backend/config/test-db.local.env` 读取或由 CI 注入 |

### 5.6 本地敏感配置示例文件

仓库只提交 `.env.example` 一类占位模板（键名 + 空值/说明）。真实值放被忽略文件，例如：

```dotenv
# 仅本地/服务器使用，禁止提交
PLUGENTO_DB_URL=jdbc:mysql://<host>:3306/<db>?useSSL=false&allowPublicKeyRetrieval=true&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=utf8
PLUGENTO_DB_USER=<user>
PLUGENTO_DB_PASSWORD=<password>
PLUGENTO_AUTH_COOKIE_SECURE=false
PLUGENTO_AUTH_SESSION_IDLE_TTL=12h
PLUGENTO_AUTH_SESSION_MAX_TTL=7d
PLUGENTO_SECRET_KEY=<random-long-secret>
PLUGENTO_TRACE_REDIS_URL=redis://<host>:6379/<db>
PLUGENTO_TRACE_OTLP_API_KEY=<random-key>
```

## 6. 变更安全相关代码时的检查清单

- 新增对外端点：明确是否公开、是否需要 ADMIN、是否写审计、是否限制大小/频率。
- 新增敏感字段：是否需 `SecretBox` 加密、是否在接口/审计/日志/异常信息中脱敏。
- 新增文件读写/解压：路径规范化与目录约束、大小上限、扩展名与内容校验。
- 新增环境变量：同步更新本文件与 `.env.example`（只写名称与占位），并检查 `application.yml` 默认值不含真实值。
- 修改认证/权限：补充或更新 `AdminApiIntegrationTest` 等集成测试，并更新 [api/api.md](../api/api.md) 与 ADR（如属架构决策）。
