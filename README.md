# Plugento

**插件化的企业 Agent 工作台底座**：把企业已有系统接成插件，业务人员用一句人话把活干完。

- 当前版本：`0.0.1-rc.1`（Step 0 骨架 + Step 1 微内核 / 登录 / 流式对话已完成）
- 架构、业务架构图、模块划分、实现计划、参考项目笔记都在 [`.agent/notes/`](.agent/notes/)（建议先从 [plugento-implementation-plan.md](.agent/notes/plugento-implementation-plan.md) 看起）

## 目录

```
backend/                  Java 25 + Spring Boot 4.1.1，Maven 10 模块
  plugento-kernel-api/    槽位契约与事件模型（不依赖 Spring）
  plugento-kernel/        微内核运行时（Step 1 起逐步实现）
  plugento-account/       账号 / 工作区 / 成员
  plugento-builtin-*/     默认 Harness / MCP Host / OpenAI 兼容模型 / 本地存储
  plugento-web/           REST / SSE / 鉴权 / 静态托管
  plugento-extension-sdk-java/  Java 扩展 SDK
  plugento-app/           启动、Flyway、守卫测试、集成测试
frontend/                 pnpm workspace（当前只有 apps/web 最小登录 + 聊天页）
.agent/notes/             架构与规划笔记（含 SVG 图）
scripts/                  本地测试辅助脚本
```

## 环境

- JDK 25、Maven 3.9+
- MySQL 8（连接信息只放环境变量或被 `.gitignore` 忽略的本地配置，绝不进仓库）

## 构建与测试

```bash
./scripts/test-db.sh mvn -B -pl plugento-app -am test   # 单测 + 集成测试（需先配好 test-db.local.env）
cd backend && mvn -B -DskipTests package                # 打可执行 jar

cd frontend
pnpm install && pnpm build                              # 前端类型检查 + 构建（apps/web）
```

数据库相关测试统一走 `scripts/test-db.sh`（见下）。

## 本地运行

数据库连接与认证密钥通过环境变量提供：

```bash
export PLUGENTO_DB_URL='jdbc:mysql://<host>:3306/plugento?useSSL=false&allowPublicKeyRetrieval=true&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=utf8'
export PLUGENTO_DB_USER='plugento'
export PLUGENTO_DB_PASSWORD='<数据库口令>'
export PLUGENTO_AUTH_SECRET='<至少 32 字符的 JWT 签名密钥>'
export PLUGENTO_SECRET_KEY='<扩展密钥加密密钥>'
export PLUGENTO_LLM_BASE_URL='https://api.deepseek.com/v1'
export PLUGENTO_LLM_MODEL='deepseek-chat'
export PLUGENTO_LLM_API_KEY='<模型 API Key>'
java -jar backend/plugento-app/target/plugento-app-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev
```

- 环境变量：`PLUGENTO_PORT`（默认 8080）、`PLUGENTO_DB_URL`、`PLUGENTO_DB_USER`、`PLUGENTO_DB_PASSWORD`、`PLUGENTO_AUTH_SECRET`、`PLUGENTO_SECRET_KEY`、`PLUGENTO_LLM_BASE_URL`、`PLUGENTO_LLM_MODEL`、`PLUGENTO_LLM_API_KEY`。连接串里的 `connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true` 两个参数缺一不可。
- `dev` profile 会加载 `db/devdata` 的开发种子账号：`admin` / `plugento-dev`（仅本地开发使用）。
- 前端开发：`cd frontend && pnpm dev`（默认 5173，代理 `/api` 到 8080）。

## 数据库测试

`scripts/test-db.sh` 用于数据库相关测试。当前约定直接使用**服务器上的 MySQL 测试库** `plugento_test`（不碰本机 MySQL 服务）；连接信息只写在被 `.gitignore` 忽略的 `backend/config/test-db.local.env`（变量：`PLUGENTO_TEST_DB_URL` / `PLUGENTO_TEST_DB_USER` / `PLUGENTO_TEST_DB_PASSWORD`），也可以直接导出同名环境变量。

- 远程测试库不派生独占库（账号只授权 `plugento_test`），同一时刻只跑一轮测试
- 若把 URL 指向本机 `127.0.0.1` / `localhost`，脚本会自动派生独占库 `plugento_run_<时间>_<pid>` 并在成功后删除
