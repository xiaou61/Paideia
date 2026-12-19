# 09 · 测试、CI 与交付

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19

## 1. 测试分层

### 1.1 后端单元/契约测试（各模块 `src/test`）

| 模块 | 测试 | 覆盖 |
| --- | --- | --- |
| `plugento-kernel` | `ModuleRegistryTest`（4） | 可选模块能力汇总与排序、重复 id/缺失依赖启动失败、空注册表 |
| `plugento-builtin-harness` | `AcpHarnessEngineTest` | ACP 外部 Harness 适配 |
| `plugento-builtin-llm` | `OpenAiCompatibleModelProviderTest` | OpenAI 兼容流式与 tool_calls 归一化 |
| `plugento-builtin-mcp` | `McpToolProviderTest` | MCP 工具发现、调用、错误处理 |
| `plugento-extension-sdk-java` | `ExtensionManifestBuilderTest` | Java 扩展 SDK manifest 构建与校验 |

### 1.2 后端应用集成测试（`plugento-app`，共 16 个，真实 MySQL + 真实插件进程）

| 测试类 | 用例数 | 覆盖 |
| --- | --- | --- |
| `AdminApiIntegrationTest` | 1 | 管理端全链路：登录、扩展/配置/槽位/模型/Agent/技能/成员/用量/审计分页、权限校验 |
| `ChatFlowIntegrationTest` | 1 | Cookie 会话登录 → 会话 → Run → 工具确认 → SSE/完成 → 消息与步骤（含 Trace 异步落库等待）、退出吊销与跨站 CSRF 拒绝 |
| `CommunityPluginTrustTest` | 1 | `community` 插件所有工具强制确认 |
| `ExcelReconcilePocTest` | 2 | Excel 对账 POC（读表、按主键比对、生成差异表 Artifact） |
| `MigrationVersionFormatTest` | 1 | Flyway 迁移文件名 14 位时间戳格式 |
| `ModularityTest` | 2 | 模块依赖规则、无环、跨模块仅 api 包 |
| `TraceIntegrationTest` | 4 | OTLP JSON、OTLP Protobuf、采样（保留/丢弃）、retention 清理 |
| `TraceGrpcIntegrationTest` | 1 | gRPC OTLP 鉴权与入库 |
| `ExternalAgentIntegrationTest` | 1 | 外部运行底座：模块能力清单、内置底座补齐、底座 CRUD/密钥不回显、创建 Agent 选择 `runtimeKind`、`/agents` 目录、会话绑定 AgentProfile、ACP 运行（文本/工具/权限请求）、SSE、审计、底座停用后创建会话 400 与清理 |
| `GatewayAdminProxyIntegrationTest` | 1 | 网关管理无感代理：`model-gateway` 能力清单、匿名 401、Cookie 会话转发、后端注入内部 Token、写请求透传、SSE 透传、未知路径 404 |
| `SessionAuthIntegrationTest` | 1 | 服务端会话：HttpOnly/SameSite Cookie、库内只存哈希、空闲超时后 401 并吊销会话 |
| `ArchitectureGuardTest` | 4 | 固定架构检查：kernel-api 框架无关、Controller 不直连持久化层、`/api/v1` 写接口必须有 `@AuditAction`（`AuthController` 手动审计白名单）、前端业务应用只通过 `@plugento/ui` 引用组件库 |

### 1.3 前端与 SDK 检查

- `cd frontend && pnpm -r build`：`@plugento/core`、`@plugento/ui`、`@plugento/plugin-ui`、`@plugento/gateway-admin`、`apps/web`、`apps/admin`、`apps/gateway` 类型检查与构建（`apps/gateway` 产物输出到 `gateway/internal/web/dist` 并由 Go embed 打包）。
- `cd gateway && go test ./...`：Go 模型路由网关单测/集成测试（`internal/contextinfo` token 估算与上下文分块、`internal/gateway` 假上游回退/流式 usage/Responses/客户端 Key 鉴权/管理员鉴权测试）。
- `cd sdk/plugin-sdk-ts && node --test test/plugin.test.mjs`：TS 插件 SDK 单测。
- `python -m py_compile sdk/plugin-sdk-python/plugento_sdk.py sdk/channel-sdk/channel_sdk.py plugins/excel/server.py plugins/text-tools/server.py`：Python 插件/SDK 语法检查。
- `javac -d <out> sdk/plugin-sdk-java/src/main/java/io/github/xiaou61/plugento/pluginsdk/*.java`：Java 插件 SDK 编译检查。

### 1.4 手工/浏览器自测（部署后）

- 工作台：登录、切换 Agent、新建会话、发送消息、SSE 流式、工具确认卡、产物下载、会话分页。
- 管理端：9 个页面、分页（10/20/50/跳页）、Agent 模板/图标上传、技能模板、槽位拖拽、扩展安装/配置/日志/回滚、运行详情三 Tabs、审计详情与互链。
- 对外 OTLP：`POST /v1/traces`（JSON/Protobuf）正确/错误 key、采样行为；gRPC 4317 端口监听与鉴权（公网可达性取决于防火墙放行）。
- 外部运行底座（模块开启时）：管理端「运行底座」查看/编辑内置底座；「Agent 市场」新建 Agent 选择运行底座（Claude Code / Codex / Pi）；工作台选择该 Agent → 新建会话 → 流式文本与工具卡片；运行记录/审计可见。
- 模型路由网关（嵌入形态）：登录 Plugento 管理端 → 能力清单含 `model-gateway` 时出现「路由网关」菜单（无二次登录/Admin Token 输入）→ 新增 Provider/Key → 新增模型路由 → 签发客户端 Key → 用虚拟 Key 调 8042 `/v1/chat/completions`（流式/非流式）与 `/v1/responses` → 管理端流转图实时动画与最近请求更新、SSE 经后端代理「实时更新」→ 请求日志详情展示路由轨迹与上下文分块；验证 8042 根路径/`/admin/api` 404、`/v1/*` 无 Key 401、错误模型 403/404、失败回退与 Key 冷却。
- 自测时使用临时测试数据并在必要时清理；不得把真实管理员口令、key 写入仓库或截图文档。

## 2. 本地运行测试

### 2.1 测试数据库约定

- **不使用本机 MySQL 服务**（root 密码未知/不动本机服务）；测试统一使用服务器上的测试实例。
- 连接信息只写在被忽略的 `backend/config/test-db.local.env`（`PLUGENTO_TEST_DB_URL/USER/PASSWORD`）。
- `scripts/test-db.sh` 行为：
  - 测试库地址指向本机（`127.0.0.1`/`localhost`）时，自动派生独占库 `plugento_run_<时间>_<pid>`（`createDatabaseIfNotExist=true`），成功后自动删除；失败或 `--keep` 时保留并提示 `--drop` 命令。
  - 远程测试库不派生独占库（账号通常只授权测试库，库名必须以 `_test` 或 `_e2e` 结尾，否则脚本拒绝运行）；远程库是共享资源，**同一时刻只跑一轮**测试。
  - 脚本内部会 `cd backend`，请始终从仓库根目录调用。

```bash
# 仓库根目录执行（Git Bash）
./scripts/test-db.sh mvn -B -pl plugento-app -am test

# 仅跑某几个测试（-am 会带上游模块，需关闭“无匹配测试即失败”）
./scripts/test-db.sh mvn -B -pl plugento-app -am test -Dtest=TraceIntegrationTest,TraceGrpcIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false

# 本机库模式下保留本次独占库用于排查；之后手动删除（远程库不适用）
./scripts/test-db.sh --keep mvn -B -pl plugento-app -am test
./scripts/test-db.sh --drop <库名>
```

> 注意：脚本内部会 `cd backend`，在 Git Bash 中请在仓库根用 `./scripts/test-db.sh` 调用，不要依赖调用后的当前目录。

### 2.2 常用命令

```bash
# 前端构建
cd frontend && pnpm install --frozen-lockfile && pnpm -r build

# TS 插件 SDK 测试
cd sdk/plugin-sdk-ts && node --test test/plugin.test.mjs

# Go 模型路由网关测试 / 交叉编译
cd gateway && go test ./... && GOOS=linux GOARCH=amd64 go build -trimpath -ldflags "-s -w" -o dist/plugento-gateway-linux-amd64 ./cmd/plugento-gateway

# 后端打包（产出 backend/plugento-app/target/plugento-app-<version>.jar）
cd backend && mvn -B -DskipTests package
```

- 测试 profile：`src/test/resources/application-test.yml` 使用 `PLUGENTO_TEST_DB_*`，Flyway 加载 `db/migration` + `db/devdata`，Trace 使用内存队列、采样率 1.0、gRPC 关闭（由专门测试启动/覆盖）。
- 测试依赖：Python 3.12 + `openpyxl==3.1.5`（Excel 插件）。

## 3. CI（GitHub Actions）

工作流 `.github/workflows/ci.yml`，触发：push 到 `master`、任意 PR；权限 `contents: read`。

| Job | 环境 | 步骤 |
| --- | --- | --- |
| `backend`（Backend tests） | ubuntu-latest，MySQL 8.0 service，Temurin Java 25，Python 3.12 | checkout → 安装 `openpyxl==3.1.5` → `bash scripts/test-db.sh mvn -B -pl plugento-app -am test` → `javac` 编译 Java 插件 SDK |
| `gateway`（Model routing gateway (Go)） | ubuntu-latest，Go 1.26（`go-version-file: gateway/go.mod`） | checkout → `cd gateway && go test ./...` |
| `frontend`（Frontend and SDK checks） | ubuntu-latest，pnpm 12，Node 24，Python 3.12 | checkout → `pnpm install --frozen-lockfile` → `pnpm -r build` → `node --test test/plugin.test.mjs` → `python -m py_compile ...` |

- CI 中 MySQL 的 `root/root` 仅为一次性容器凭据；测试 profile 中的 auth/secret key 为测试专用假值。
- 合并前必须三个 job 全绿；历史 JWT 问题见 [ADR-0007](../adr/ADR-0007-jwt-jti.md)（已由 [ADR-0017](../adr/ADR-0017-opaque-session-cookie-auth.md) 取代）。

## 4. 交付流程（Runbook）

> 地址、端口、账号、口令、服务器路径等只存在运维本机/服务器，不写入本仓库。

1. **变更前**：在 `spec/` 中更新/新增规格与 ADR（如涉及决策），必要时在 `.agent/` 记录调研过程。
2. **本地验证**：后端测试（`scripts/test-db.sh`）、前端构建、SDK 检查；涉及界面时本地或预发自测。
3. **打包**：`mvn -B -DskipTests package` 确认成功且 jar 大小合理（避免锁文件/半成品包）；前端 `pnpm -r build` 产出 `apps/web/dist`、`apps/admin/dist` 与内嵌到 Go 的 `gateway/internal/web/dist`；如部署网关，再交叉编译 Linux `plugento-gateway` 二进制。
4. **部署**：仅部署到运维指定的当前服务器（quick-server；旧服务器已停用不再同步）。上传 jar 与前端 dist → 替换产物 → 重启 `plugento.service` → 查看服务状态与健康检查；网关为可选服务（独立 systemd unit + 数据目录 + 600 权限 `EnvironmentFile`），重启/升级时替换二进制并检查 `/healthz`。
5. **生产配置**：服务器 `EnvironmentFile`（600）配置业务库、`PLUGENTO_SECRET_KEY`、`PLUGENTO_AUTH_COOKIE_SECURE`/会话 TTL（HTTPS 后设 `cookie-secure=true`）、模型 Key、Trace 相关变量；网关注入 `PLUGENTO_GATEWAY_SECRET_KEY`、`PLUGENTO_GATEWAY_ADMIN_TOKEN`、`PLUGENTO_GATEWAY_REQUIRE_CLIENT_KEY=true`；Plugento 后端注入 `PLUGENTO_GATEWAY_ENABLED=true`、`PLUGENTO_GATEWAY_URL=http://127.0.0.1:9000` 与相同值的 `PLUGENTO_GATEWAY_ADMIN_TOKEN`；Redis 使用独立 DB 编号避免与同机其他业务冲突；OTLP API Key 单独文件保管。
6. **反向代理**：nginx 同源提供 `/`（web）、`/admin/`（admin）、`/api/`、`/v1/traces`、`/actuator/health`；`/v1/traces` 需单独 location 反代到后端；生产启用 HTTPS 监听并设置 `PLUGENTO_AUTH_COOKIE_SECURE=true`（HTTP 端口 308 跳转 HTTPS，`/api/` 传 `Host`、`X-Forwarded-Proto`、`X-Forwarded-Host`，后端配置 `server.forward-headers-strategy=framework`）；网关单独一个 nginx 端口只反代 `/v1/` 与 `/healthz` 到网关回环地址（其余路径 404；关闭 `proxy_buffering`、`proxy_read_timeout` ≥ 600s 以支持 SSE/长流），管理页经 Plugento 管理端 `/api/` 代理访问。
7. **部署后验证**：健康检查、工作台/管理端冒烟、关键 API、OTLP smoke（正确/错误 key、采样）、日志无异常；gRPC 端口需云安全组/防火墙放行才可从公网直连。
8. **提交与推送**：代码 + `spec/` 更新 + `.agent/` 必要记录一起提交；提交信息说明变更；按需 `git push`（需用户授权）。
9. **回滚**：保留上一版 jar 与前端产物；数据库迁移只增不回滚，回滚应用前确认旧版本兼容新表结构。

## 5. 版本与发布

- 版本从 `0.0.1` 起，按 `0.0.1-rc.N` 迭代（当前 `0.0.1-rc.1`）。
- 未经用户明确指示不发正式版、不打 tag、不创建 GitHub Release。
- 每个需求完成后同步更新相关 `spec/` 文档并在提交中说明验证结果。

## 6. 质量门禁（合并/推送前）

- [ ] 后端相关测试通过（至少受影响的集成测试 + `ModularityTest` + `MigrationVersionFormatTest`）
- [ ] 前端 `pnpm -r build` 通过（若改前端）
- [ ] `cd gateway && go test ./...` 通过（若改网关）
- [ ] SDK 检查通过（若改 SDK/插件）
- [ ] `spec/` 已同步（接口/表/环境变量/页面/决策/实现日志）
- [ ] 敏感信息扫描无命中；未提交忽略文件
- [ ] CI 三个 job 绿（推送后确认）

## 7. 当前测试与交付缺口

- 压测脚本、性能基线与 SLO 未建立（计划见 `.agent/topics/agent-run-tracing.md` 第 6 节）。
- 前端缺少自动化单测/E2E 脚本入库（当前以构建检查 + 部署后浏览器自测为主）。
- Trace gRPC 4317 公网可达性依赖云安全组放行，目前仅本机/内网验证。
- 审计日志尚无自动归档/清理策略。

## 8. 固定架构检查（防 AI 生成代码跑偏）

| 检查 | 位置 | 拦住什么 |
| --- | --- | --- |
| `ModularityTest` | `plugento-app` 测试 | POM 内部依赖越界、跨模块 import 非 `.api.` 包、模块循环依赖、内核依赖 builtin |
| `ArchitectureGuardTest` | `plugento-app` 测试 | `kernel-api` 混入 Spring/MyBatis 依赖；Controller 直接访问 Mapper/Row；`/api/v1` 写接口漏加 `@AuditAction`；前端业务应用绕过 `@plugento/ui` 直接依赖 antd 系列 |
| `ModuleRegistryTest` | `plugento-kernel` 测试 | 可选模块重复 id、依赖缺失时未 fail-fast、能力清单聚合错误 |
| `MigrationVersionFormatTest` | `plugento-app` 测试 | Flyway 迁移文件名不符合 14 位时间戳 |
| `ExternalAgentIntegrationTest` 等集成测试 | `plugento-app` 测试 | 核心链路回归；默认关闭模块时 `/capabilities` 不含能力、外部接口 404（在 `AdminApiIntegrationTest` 中校验） |

以上检查都在每次 `./scripts/test-db.sh mvn -B -pl plugento-app -am test` 与 CI 中自动运行；AI/贡献者提交代码前不需要额外工具，但必须让这些守卫测试通过。
