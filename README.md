# Plugento

**插件化的企业 Agent 工作台底座**：把企业已有系统接成插件，业务人员用一句人话把活干完。

- 当前版本：`0.0.1-rc.1`（微内核 + 14 槽位、登录与流式会话、Excel 对账 POC、多 Agent 与技能市场、扩展生命周期与配置注入、统一分页与管理员审计、白蓝简约企业 UI、Agent 运行追踪与 OTLP/采样）
- **设计与规范真源（元仓库）在 [`spec/`](spec/README.md)**：按文件夹分为 `product/`、`architecture/`（含 `diagrams/`）、`api/`、`frontend/`、`agents/`、`extensions/`、`operations/`、`adr/`，覆盖产品、架构与数据、接口、前端、Agent/技能、扩展/SDK、审计追踪、安全配置、测试交付与决策记录；新需求同步更新对应文档即可，约定见 [`AGENTS.md`](AGENTS.md) 与 [`spec/README.md`](spec/README.md)
- 过程笔记与专题调研保留在 [`.agent/notes/`](.agent/notes/) 与 [`.agent/topics/`](.agent/topics/)（[Agent 运行追踪](.agent/topics/agent-run-tracing.md) 已调研并落地 MVP 与增强，待压测）

## 目录

```
backend/                  Java 25 + Spring Boot 4.1.1，Maven 12 模块
  plugento-common/         零依赖通用工具（JSON / 摘要 / 文本 / 错误 / 数字解析）
  plugento-kernel-api/    槽位契约与事件模型（不依赖 Spring）
  plugento-kernel/        微内核运行时（Step 1 起逐步实现）
  plugento-account/       账号 / 工作区 / 成员
  plugento-builtin-*/     默认 Harness / MCP Host / OpenAI 兼容模型 / 本地存储
  plugento-web/           REST / SSE / 鉴权 / 静态托管
  plugento-extension-sdk-java/  Java 扩展 SDK
  plugento-external-agent/  可选外部 Agent 模块（ACP 连接器 + LOCAL/DOCKER 沙箱，默认关闭）
  plugento-app/           启动、Flyway、守卫测试、集成测试
frontend/                 pnpm workspace：apps/web（工作台）、apps/admin（管理端）、packages/core（API/SSE/类型）、
                          packages/ui（Ant Design 6 + Ant Design X 2 + ProComponents 3 封装的白蓝简约企业主题组件库）
plugins/                  工具插件：excel（对账）、text-tools（示例）、_template（模板）
sdk/plugin-sdk-python/    Python 插件 SDK
sdk/plugin-sdk-ts/        TypeScript / JavaScript 插件 SDK（MCP stdio）
sdk/plugin-sdk-java/      零依赖 Java 插件 SDK（MCP stdio）
sdk/channel-sdk/          渠道 SDK（Webhook 签名 / 消息结构）
sdk/ui-sdk/               插件 UI 协议（plugin-ui/v1）说明
sdk/harness-acp/          ACP Harness 适配说明
docker/agent-runtime/     外部运行底座统一镜像（OpenClaude/Codex/Pi 的 ACP 适配器与包装脚本）
gateway/                 独立 Go 模型路由网关（MVP：/v1 转发、多 Key/回退、SQLite 配置、流转图管理 UI，内嵌于二进制）
frontend/apps/gateway/   模型路由网关管理端前端（构建产物嵌入 gateway 二进制）
docs/                     插件开发指南等产品文档
spec/                     设计与规范元仓库（按文件夹：product/ architecture/ api/ frontend/ agents/ extensions/ operations/ adr/）
.agent/notes/             架构与规划笔记（含 SVG 图）
scripts/                  本地测试辅助脚本
```

## 前端组件库

- 组件库统一放在 `@plugento/ui`（`frontend/packages/ui`），基于 **Ant Design 6**、**Ant Design X 2**（对话组件：Bubble / Sender / Conversations / ThoughtChain / Welcome）和 **Ant Design ProComponents 3**（ProLayout / ProTable / ModalForm），全部 MIT 协议。
- 业务应用只从 `@plugento/ui` 导入组件，不直接依赖 antd；简约白蓝企业主题 token（`theme.tsx`）、CSS 变量与基础样式（`styles/base.css`）、中文 locale 和 `PlugentoProvider` 都在 `@plugento/ui` 内维护，便于后续整体换肤或二开。
- 管理端所有列表统一使用 `PagedTable`（默认 10 条/页，可切换 10/20/50，显示总数与快速跳转）；后端统一返回 `PageResult<T>`（`items / total / page / size`）。
- 登录（含失败）、令牌刷新（含失败）、退出与所有写操作通过 `@AuditAction` + `AuditLogInterceptor` 统一记录到 `audit_logs`；审计详情包含脱敏后的请求参数与字段级 before/after 变更差异（密码、令牌、密钥等自动打码），管理端「操作日志」页支持分页、按操作人/动作/结果筛选，并可点开详情抽屉查看请求与变更 JSON。

## 已实现能力（0.0.1-rc.1）

- **14 个槽位全部有契约与默认实现**：HARNESS、MCP_HOST、TOOL_PROVIDER、MODEL_PROVIDER、FILE_STORAGE、CONTEXT、CHANNEL、TRIGGER、EXECUTOR、POLICY、IDENTITY、EXTENSION_SOURCE、TELEMETRY、UI；管理端「槽位绑定」页以中文卡片 + 拖拽切换实现（POLICY / EXECUTOR 等提供多套内置实现）。
- **多 Agent 与市场**：工作区可维护多个 Agent，每个 Agent 可组合多个技能并绑定到会话，支持上传自定义图标（PNG / JPG / WebP / GIF，emoji 回退且支持 `@plugento/ui` 的 `AgentIcon` 组件）；管理端「Agent 市场」支持模板安装/编辑/设为默认（新建/编辑 Agent 可选运行底座；模型配置支持「获取模型」弹窗从服务商 `/models` 拉取并点选），「技能市场」支持插件技能、自定义技能与模板安装；工作台新建会话可选择 Agent。
- **扩展生命周期**：manifest 校验（apiVersion / id / kind / trustLevel / minHostVersion / config / capabilities / resource / skills）、zip 安装与版本归档、版本历史与回滚、配置项 schema（secret 字段加密且不回显，并以 `PLUGENTO_CONFIG_<key>` 注入插件进程）、插件 stderr 环形日志与健康查询。
- **管理端**：分组导航（4 组 9 页）、统一分页、操作日志详情（请求参数与变更差异）、自定义技能 CRUD（与插件技能合并可用）、用量统计（汇总 + 明细）、运行详情 820px 抽屉三 Tabs（步骤瀑布图与时间线、事件、关联审计日志互链）；工作台会话列表同样统一分页。
- **扩展与插件 SDK**：Java 扩展 SDK（manifest 构建器 / 配置字段 / 槽位注册）、Python / TypeScript / Java 插件 SDK、渠道 SDK、UI SDK 与 `@plugento/plugin-ui` iframe 宿主、ACP Harness 适配。
- **Agent 可选运行底座（可选模块，默认关闭）**：`plugento-external-agent` 让新建/编辑 Agent 时可以选择运行底座：自建（NATIVE）或 Claude Code / Codex / Pi 等外部底座，外部底座在 Docker 云端沙箱中经 ACP 执行，不占用 14 槽位；内置底座自动补齐（默认镜像 `plugento-agent-runtime:latest`，定义见 [`docker/agent-runtime/`](docker/agent-runtime/README.md)）、密钥加密、管理端「运行底座」页、工作台「外部」标签与工具卡片；通过 `PLUGENTO_EXTERNAL_AGENTS_ENABLED=true` 开启。
- **模型路由网关（MVP，独立 Go 数据面 + 无感嵌入管理端）**：OpenAI 兼容数据面 `/v1/chat/completions`、`/v1/responses`、`/v1/models`；管理端可配置 Provider 与多 Key 池（AES-256-GCM 加密）、模型别名/上下文窗口/路由优先级与权重、客户端虚拟 Key 与模型白名单；首字节前失败自动切换 Key/路由并冷却；管理页面（共享包 `@plugento/gateway-admin`）嵌入 Plugento 管理端「路由网关」菜单，复用系统 HttpOnly Cookie 会话，经后端代理 `/api/v1/admin/gateway/**` 注入内部 Token 并透传 SSE，无需 OAuth 或第二个登录页；SSE 实时流转图动画、最近请求决策链、路由轨迹与上下文窗口分块/提示词缓存命中展示；`PLUGENTO_GATEWAY_REQUIRE_CLIENT_KEY=true` 强制虚拟 Key 鉴权；详见 [`gateway/README.md`](gateway/README.md)。
- **Agent 运行追踪（MVP）**：独立 Trace 表（`trace_runs` / `trace_spans` / `trace_events`）+ 独立 MySQL 连接池；热路径只入队（Redis Streams，未配置时内存队列），后台批量写入；Run 状态/usage/审计留在业务 MySQL；OTLP/HTTP JSON + Protobuf 入口 `POST /v1/traces` 与 gRPC 4317；分级采样（默认 0.2，错误/Run 摘要/确认事件始终保留）；7/30/90 天分级保留清理；管理端运行详情抽屉提供步骤瀑布图、事件时间线与关联审计日志互链。
- **CI**：`.github/workflows/ci.yml` 在 GitHub Actions 上跑后端测试（MySQL 8 服务容器）、Go 网关测试、前端构建、TS SDK 测试、Python/Java SDK 检查。

## 环境

- JDK 25、Maven 3.9+
- MySQL 8（连接信息只放环境变量或被 `.gitignore` 忽略的本地配置，绝不进仓库）

## 构建与测试

```bash
./scripts/test-db.sh mvn -B -pl plugento-app -am test   # 单测 + 集成测试（需先配好 test-db.local.env）
cd backend && mvn -B -DskipTests package                # 打可执行 jar

cd frontend
pnpm install && pnpm -r build                           # 前端类型检查 + 构建（apps/web、apps/admin）
```

数据库相关测试统一走 `scripts/test-db.sh`（见下）。插件开发与接入见 [docs/plugin-development.md](docs/plugin-development.md)。

## 本地运行

数据库连接与认证密钥通过环境变量提供：

```bash
export PLUGENTO_DB_URL='jdbc:mysql://<host>:3306/plugento?useSSL=false&allowPublicKeyRetrieval=true&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=utf8'
export PLUGENTO_DB_USER='plugento'
export PLUGENTO_DB_PASSWORD='<数据库口令>'
export PLUGENTO_AUTH_COOKIE_SECURE='false'
export PLUGENTO_SECRET_KEY='<扩展密钥加密密钥>'
export PLUGENTO_LLM_BASE_URL='https://api.deepseek.com/v1'
export PLUGENTO_LLM_MODEL='deepseek-chat'
export PLUGENTO_LLM_API_KEY='<模型 API Key>'
java -jar backend/plugento-app/target/plugento-app-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev
```

- 环境变量：`PLUGENTO_PORT`（默认 8080）、`PLUGENTO_DB_URL`、`PLUGENTO_DB_USER`、`PLUGENTO_DB_PASSWORD`、`PLUGENTO_AUTH_COOKIE_NAME`、`PLUGENTO_AUTH_COOKIE_SECURE`、`PLUGENTO_AUTH_SESSION_IDLE_TTL`、`PLUGENTO_AUTH_SESSION_MAX_TTL`、`PLUGENTO_SECRET_KEY`、`PLUGENTO_LLM_BASE_URL`、`PLUGENTO_LLM_MODEL`、`PLUGENTO_LLM_API_KEY`。连接串里的 `connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true` 两个参数缺一不可。
- `dev` profile 会加载 `db/devdata` 的开发种子账号：`admin` / `plugento-dev`（仅本地开发使用）。
- 可选：`PLUGENTO_ACP_COMMAND`（如 `goose acp`）会登记 `harness-acp` 扩展，可在管理端把 Harness 槽位切到外部 ACP agent。
- 前端开发：`cd frontend && pnpm --filter @plugento/web dev`（5173，工作台）与 `pnpm --filter @plugento/admin dev`（5174，管理端）。

## 数据库测试

`scripts/test-db.sh` 用于数据库相关测试。当前约定直接使用**服务器上的 MySQL 测试库** `plugento_test`（不碰本机 MySQL 服务）；连接信息只写在被 `.gitignore` 忽略的 `backend/config/test-db.local.env`（变量：`PLUGENTO_TEST_DB_URL` / `PLUGENTO_TEST_DB_USER` / `PLUGENTO_TEST_DB_PASSWORD`），也可以直接导出同名环境变量。

- 远程测试库不派生独占库（账号只授权 `plugento_test`），同一时刻只跑一轮测试
- 若把 URL 指向本机 `127.0.0.1` / `localhost`，脚本会自动派生独占库 `plugento_run_<时间>_<pid>` 并在成功后删除
