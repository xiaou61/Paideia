# Plugento 实现计划（0.0.1-rc.1）

> 2026-12-18 · 配套：[架构设计](plugento-architecture.md) · [模块划分](plugento-modules.md) · [参考项目笔记](plugento-references.md)

**目标**：`0.0.1-rc.1` 的范围 = 架构与模块文档里描述的全部内容；核心验收是 POC——**上传两张 Excel → 一句话 → 拿到差异表，全程可见工具调用与确认**。

**原则**：垂直切片优先；边界先按文档劈好，不写空壳实现；每一步都有可验证产物；不提前做 POC 用不到的功能（插件市场、RAG、工作流搭建器、多租户、Docker 沙箱）。

### 进度（2026-12-18）

- [x] Step 0 仓库骨架与护栏（10 模块、kernel-api 契约、19 张表 Flyway、ModularityTest、test-db.sh）
- [x] Step 1 微内核 + 登录 + 流式对话（SlotRegistry / Run 状态机 / ModelGateway / builtin-harness / builtin-llm / 账号 JWT+refresh / SSE / 最小前端）
- [x] Step 2 POC 垂直切片（builtin-mcp + Excel 插件 + ToolGateway/PolicyGate + 确认流 + Artifact + 上传 + 工作台三栏；POC 集成测试通过）
- [x] Step 3 管理端与扩展闭环（扩展启停 + extension_installations、槽位绑定 capability_bindings、助手、模型 Profile（密钥加密）、成员、运行记录、技能展示、apps/admin）
- [x] Step 4 扩展性验证与收尾（Python 插件 SDK + 插件模板 + text-tools 第二插件 + ACP Harness 适配 + docs/plugin-development.md + 2 个前端构建）
- [x] 质量补强（通用工具 plugento-common、@plugento/core/ui、Ant Design 6 组件库封装、统一分页 PageQuery/PageResult + PagedTable、audit_logs 操作日志中心）
- [x] 完整能力补齐（14 个槽位契约与默认实现、扩展配置/日志健康/升级回滚、自定义技能 CRUD、用量统计、运行详情时间线、Java 扩展 SDK、TS/Java 插件 SDK、channel/ui SDK、plugin-ui 宿主）

---

## 1. 路线总览（按 5 个可验证检查点推进）

```
Step 0 仓库骨架与护栏
  ↓
Step 1 微内核 + 登录 + 流式对话（无工具）          ← 检查点 A
  ↓
Step 2 POC 垂直切片（MCP + Excel 插件 + 确认 + 产物） ← 检查点 B = rc.1 核心验收
  ↓
Step 3 管理端与扩展闭环（扩展/槽位/助手/技能/模型/成员/运行记录） ← 检查点 C
  ↓
Step 4 扩展性验证与开源收尾（SDK / testkit / ACP / 第二插件 / 文档） ← 检查点 D
```

---

## 2. Step 0：仓库骨架与护栏（第一刀，最小可运行）

**做什么**
- 建 `backend/` 父 POM：Java 25 + Spring Boot 4.1.x，10 个 Maven 模块骨架（POM + 包目录；先不写业务实现）
- 建 `plugento-app`：启动类、`application.yml`（本地敏感配置走被忽略文件 / 环境变量）、`/actuator/health`
- Flyway 初始迁移（14 位时间戳）：把文档里的 **19 张表**结构基线一次建齐；后续只做增量迁移
- 护栏测试：`ModularityTest`（模块依赖只能走 `api` 包、禁止循环、内核不依赖 builtin）、迁移文件名格式校验
- 建 `scripts/test-db.sh`：数据库测试默认走服务器上的测试库 `plugento_test`（连接信息只放本地被忽略的 `backend/config/test-db.local.env`）；本机库场景才派生独占库，避免并发互踩
- 前端暂不建；Step 2 再搭 pnpm workspace 的 `apps/web`

**验收**
- 干净 MySQL 8 上启动成功，Flyway 建出 19 张表，`/actuator/health` 返回 200
- `mvn test` 通过（含 `ModularityTest`）
- 无任何凭据进入被跟踪文件

---

## 3. Step 1：微内核 + 登录 + 流式对话（检查点 A）

**做什么**
- `plugento-kernel-api`：全部槽位契约（`HarnessEngine`、`ToolProvider`、`McpHost`、`ModelProvider` 等 14 个）+ `HarnessRequest / HarnessEvent`、`ToolDescriptor`、`plugin.json` 模型、错误码；不依赖 Spring
- `plugento-kernel`：`SlotRegistry` + 默认绑定、`ExtensionManager` 最小版（注册内置扩展描述）、`RunOrchestrator` + 状态机（先验落库）、`ModelGateway`（Profile 选择、token 计量）、`ContextBuilder` 基础版、`EventBus`、`SecretBox`（AES-256-GCM）、MySQL 持久化
- `plugento-account`：登录（JWT access + 不透明 refresh 哈希链）、工作区、成员与 `ADMIN / MEMBER` 角色
- `plugento-builtin-llm`：OpenAI 兼容协议流式 + `tool_calls` 归一化（先用一个适配器覆盖 DeepSeek / 通义 / Ollama）
- `plugento-builtin-harness`：**先写一个纯 Java 薄循环**（不发散、无框架耦合）打通 POC；`AgentScope Java 2.x` 适配作为同槽位第二个实现后补（见第 8 节）
- `plugento-web`：`/api/v1/auth/*`、`sessions`、`runs`、`runs/{id}/events`（SSE）；CORS
- 最小前端：登录页 + 会话聊天页（消息流、SSE 流式回复）

**验收**
- 登录 → 建会话 → 发消息 → 流式回复 → 刷新后历史仍在；`runs / run_steps` 有记录
- `builtin-harness` 与 `builtin-llm` 都是通过 `SlotRegistry` 绑定进来的；模块依赖测试通过

---

## 4. Step 2：POC 垂直切片（检查点 B = rc.1 核心验收）

**做什么**
- `plugento-builtin-mcp`：用官方 **MCP Java SDK** 做协议层；`McpHost`（stdio 子进程托管：懒启动、空闲停、崩溃重启、日志环形缓冲、超时/并发）+ `McpToolProvider`
- `plugins/excel`（Python，MCP stdio）：`excel__list_sheets`、`excel__read_table`、`excel__diff_tables`（只读）+ `excel__write_result`（写，需确认）；`plugin.json`（`trust_level: verified`）+ 技能 `skills/excel-reconcile.md`（两表对账）
- `plugento-kernel`：`ToolGateway` + `PolicyGate`（只读自动只对 `builtin / verified` 生效，其余一律确认）；确认流（`WAITING_CONFIRMATION`、确认接口幂等、展示工具参数）；`ArtifactCollector`（路径不逃逸 + 登记 `files`）；`FileGateway`（上传 / 下载）；技能加载
- `plugento-builtin-harness`：工具调用循环（最多 20 步；工具结果错误回给模型；超时；取消）
- `plugento-web`：multipart 上传、附件挂到 Run、确认接口、产物下载
- 前端工作台：三栏（会话列表 / 消息流含工具调用卡与确认卡 / 右侧产物面板），上传两份 Excel、技能卡「两表对账」

**验收（POC）**
- 上传银行流水 + 账面明细 → 说一句话（或点技能卡）→ UI 可见 `read_table` 等工具调用 → `write_result` 弹确认卡 → 确认后差异表出现在右侧并可下载
- 确认前拒绝/取消不会执行写工具；`run_steps` 记录完整
- 单测 + 集成测试（用假 ModelProvider 跑通工具循环）+ 一条 e2e 覆盖主链路

---

## 5. Step 3：管理端与扩展闭环（检查点 C）

**做什么**
- `ExtensionManager` 完整版：manifest 校验（`apiVersion / contractVersion / minHostVersion / config / capabilities / resource / trust_level`）、本地目录 + zip 安装、启用/停用、升级回滚、日志与健康、配置密钥加密、`capability_bindings` 槽位绑定
- `AgentProfile`（多助手）、`skills`、`llm_profiles`、`usage_records`、运行记录的管理端 API
- 管理端 `apps/admin`：扩展、槽位绑定、模型、助手、技能、成员、运行记录
- `builtin-mcp` 补 HTTP 传输与插件日志/健康接口；`ExtensionSource` 本地实现；`TelemetryExporter` 日志 + Micrometer；`PolicyProvider` 默认规则
- 新工作区自动绑定内置默认扩展；管理员可以切换槽位绑定（无需改代码）

**验收**
- 从页面安装 / 配置 / 启用扩展并绑定槽位；密钥只显示「已配置 / 未配置」
- 管理端可建第二个助手、切模型 Profile、看运行 step 时间线
- 把某槽位改绑到另一实现并生效（至少用测试实现验证一次）

---

## 6. Step 4：扩展性验证与开源收尾（检查点 D）

**做什么**
- `plugento-extension-sdk-java` + `plugento-testkit`（槽位契约测试 / Mock 宿主）
- `sdk/plugin-sdk-python`（先做）→ `-ts` / `-java`：MCP server 封装、`plugin.json` 生成、`plugin init` 脚手架、契约测试
- `sdk/harness-acp`：ACP 客户端适配（外部 Harness，先拿 `goose acp` 做探针验证）；`channel-sdk` / `ui-sdk` / `plugin-ui` 宿主按时间余量推进
- 第二个真实工具插件（例如钉钉只读或一个 HTTP / JSON 连接器）验证插件 SDK 与槽位绑定
- 开源收尾：README、演示、`docs/plugin-development.md`、插件模板 `plugins/_template`、issue/PR 模板

**验收**
- 外部开发者照模板能写并装上第二个插件，不改核心代码
- 换一个 Harness 实现（ACP 或 AgentScope 适配）只需改槽位绑定
- 全部守卫测试 + e2e 通过，可打 `0.0.1-rc.1` 标签

---

## 7. 每步都遵守的约定

- **测试**：内环只跑受影响模块单测；数据库相关走 `scripts/test-db.sh`（服务器上的 `plugento_test` 测试库，共用库同一时刻只跑一轮）；POC 主链路保留一条 e2e
- **守卫**：`ModularityTest`、迁移时间戳格式、迁移与种子隔离、`plugin.json` schema 测试、槽位契约测试（testkit）
- **数据**：时间存 UTC；SQL 只写在 mapper 里；生产迁移只写结构；种子只放 `db/devdata`
- **凭据**：DB 口令 / JWT 密钥 / `PLUGENTO_SECRET_KEY` 只来自环境变量或被忽略的本地配置，绝不进仓库
- **提交**：每完成一轮可独立验证的切片提交一次（本地 commit 前征求你的授权）；`push` 单独授权
- **不自造**：MCP 协议层用官方 MCP Java SDK；外部 Harness 协议优先 ACP；需求不明确先按文档推荐值走，不扩张范围

---

## 8. 开工前要拍板的 3 件事（默认推荐）

| 项 | 推荐 | 说明 |
| --- | --- | --- |
| 默认 Harness | **先内置薄循环，后加 AgentScope 适配** | 薄循环代码少、完全可控，最快打通 POC；AgentScope Java 2.x 作为同槽位第二实现验证可替换性（工具调用均回调内核 ToolGateway，单闸门） |
| 仓库 / 历史 | 先在当前工作树搭骨架；**是否换新仓库 / 强制推送等你定** | 旧 Paideia 已删但未提交；不擅自 commit / push |
| 测试数据库 | 直接用服务器上的 MySQL 测试库 `plugento_test` | 连接信息只放本地被忽略的 `backend/config/test-db.local.env`；本机 MySQL 服务不动 |

---

## 9. 马上要做的第一刀（Step 0）

1. `backend/pom.xml` + 10 个模块骨架（只建 POM 与空包，不写业务）
2. `plugento-kernel-api`：先把槽位契约类型定下来（可以只落接口与 DTO，不写实现）
3. `plugento-app`：启动类 + `application.yml` + Flyway 初始迁移（19 张表）+ `ModularityTest`
4. `scripts/test-db.sh` + 最小 `README`（怎么启动、怎么跑测试）

完成后：应用能在干净 MySQL 上启动，健康检查 200，迁移 19 张表，模块边界测试通过——这就是 Step 1 的地基。
