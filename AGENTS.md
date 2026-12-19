# AGENTS.md · Plugento 仓库协作规则

本文件面向所有 AI Agent 与贡献者，规则与 [spec/README.md](spec/README.md) 一致。开始任何工作前先读 [spec/README.md](spec/README.md)，再读与任务相关的 `spec/` 文件夹文档。

## 1. 元仓库：`spec/` 是设计与规范真源

- 代码回答“现在怎么运行”；`spec/` 回答“为什么这样设计、契约是什么、哪些决策已拍板、以后改需求同步哪里”。
- 事实源优先级：**已推送代码/迁移/测试 > `spec/` > `.agent/` 笔记 > 提交历史**。发现不一致时以代码为准并立即补齐 `spec/`；若需求先行，则先改 `spec/`/ADR 再写代码。
- `.agent/notes`、`.agent/topics` 是过程笔记与专题调研，可保留探索内容；最终结论沉淀进 `spec/`。
- 维护保持轻量：不维护单独的变更日志、需求编号、流程清单或模板；新需求同步更新对应规格即可。

### 1.1 同步规则（每个需求 / 修复 / 重构）

1. **代码与 `spec/` 同一提交更新**：不允许只有代码没有规格同步的提交。
2. **按变更面更新对应文件夹**：

   | 变更内容 | 更新位置 |
   | --- | --- |
   | 产品范围/角色/定位/术语 | [spec/product/overview.md](spec/product/overview.md)、[spec/product/glossary.md](spec/product/glossary.md) |
   | 模块/依赖/槽位/运行时/部署拓扑 | [spec/architecture/overview.md](spec/architecture/overview.md) |
   | 表/列/索引/迁移/状态机/保留策略 | [spec/architecture/data-model.md](spec/architecture/data-model.md) |
   | 架构图/数据流/追踪流程 | `spec/architecture/diagrams/*.svg` |
   | REST/SSE/OTLP 接口、DTO、分页、鉴权、错误码、审计动作 | [spec/api/api.md](spec/api/api.md) |
   | 前端页面/导航/组件库/主题 token/交互 | [spec/frontend/ux.md](spec/frontend/ux.md) |
   | Agent/技能/模板/市场/会话绑定 | [spec/agents/agents-and-skills.md](spec/agents/agents-and-skills.md) |
   | 插件 manifest/生命周期/配置/槽位/SDK | [spec/extensions/extensions-and-slots.md](spec/extensions/extensions-and-slots.md) |
   | 审计/脱敏/运行追踪/采样/OTLP/Trace UI | [spec/operations/audit-and-tracing.md](spec/operations/audit-and-tracing.md) |
   | 认证授权/密钥加密/上传校验/环境变量 | [spec/operations/security-and-config.md](spec/operations/security-and-config.md) |
   | 测试/CI/构建/部署/发布 | [spec/operations/testing-and-delivery.md](spec/operations/testing-and-delivery.md) |

3. **有取舍就写 ADR**：架构、数据模型、技术选型、协议、UI 方向、安全边界、保留/采样策略等决策，在 `spec/adr/` 新增 `ADR-XXXX-短标题.md`（模板见 [spec/adr/README.md](spec/adr/README.md)）并更新索引；推翻旧决策用新 ADR 标注 `Superseded by ADR-XXXX`，不删除旧记录。
4. **图随架构更新**：架构、数据流、追踪流程变化时同步更新 `spec/architecture/diagrams/` 下对应 SVG。
5. **公开仓库脱敏（红线）**：任何被 Git 跟踪的文件（源码、配置、文档、`spec/`、`.agent/`、提交信息、PR/Issue 正文、截图）一律不得写入真实服务器地址/端口、账号、口令、Token、API Key、私钥、数据库/Redis 连接串。只允许写**环境变量名**与占位符/示例值；真实值只放服务器本机或被 `.gitignore` 忽略的本地文件（`.env.local`、`application-local.yml`、`.secrets/`、`backend/config/test-db.local.env` 等）。提交前扫描 `git diff --cached`。
6. **版本口径**：当前 `0.0.1-rc.1`，按 `0.0.1-rc.N` 迭代；`spec/README.md`、文档头与根 `README.md` 保持同步。

### 1.2 工作流

1. 读 `spec/README.md` 与相关文件夹文档；有重大取舍先写 ADR。
2. 实现代码 + 自动化测试；同一提交里更新对应 `spec/` 文档与图。
3. 验证（测试/构建/CI）→ 按授权提交、推送；部署后自测（如适用）。

## 2. 工程约定

- **模块边界**：跨模块只 import 对方 `.api.` 包（`plugento-app` 装配豁免）；内核不依赖 builtin；`ModularityTest` 必须通过。
- **统一分页**：后端列表接口返回 `PageResult{items,total,page,size}`（`PageQuery` 默认 1/10，size ≤100）；前端列表用 `@plugento/ui` 的 `PagedTable` 或统一分页器（10/20/50、总数、跳页）。
- **审计**：写接口加 `@AuditAction`（中文描述）；服务层用 `AuditChanges` 记录 before/after；敏感字段同步加入 `WebAuditSupport` 脱敏；认证类事件在 `AuthController` 显式记录。
- **数据库迁移**：Flyway 文件名 `V<yyyyMMddHHmmss>__desc.sql`（14 位时间戳）；已应用迁移不改，只增；`MigrationVersionFormatTest` 校验。
- **加密与脱敏**：敏感字段用 `SecretBox`（`PLUGENTO_SECRET_KEY` 派生 AES-256-GCM），接口只回显 `hasApiKey`/`configuredSecrets`；审计/日志不出现明文。
- **前端**：业务应用只从 `@plugento/ui` 导入组件（底层 AntD 6 / Ant Design X 2 / ProComponents 3）；主题 token 集中在 `packages/ui/src/theme.tsx` 与 `styles/base.css`；白蓝简约企业风（[ADR-0003](spec/adr/ADR-0003-clean-white-blue-enterprise-ui.md)），不回到玻璃拟态。
- **扩展/插件**：manifest 校验、zip ≤20MB 且防路径逃逸、`community` 信任等级所有工具需确认、插件配置 `PLUGENTO_CONFIG_<key>` 注入且 secret 加密、保存配置后 `ToolRegistry.resetProvider` 重置连接、stderr 环形日志（保留 500 行）。
- **运行追踪**：热路径只入队不阻塞；业务状态与 Trace 库分离；Trace 表保留 7/30/90 天；采样/OTLP 变更需更新 [spec/operations/audit-and-tracing.md](spec/operations/audit-and-tracing.md) 与 ADR。
- **环境变量**：新增/改名同步 `backend/plugento-app/src/main/resources/application.yml`、[spec/operations/security-and-config.md](spec/operations/security-and-config.md)、根 `.env.example`（只写名称与占位）。
- **代码质量**：复用现有工具/组件，避免重复造轮子；公共逻辑抽到 `plugento-common` 或共享包；不提交无关重构。
- **固定架构检查**：`ModularityTest`（模块依赖/仅 `.api.` 导入/无环）、`ArchitectureGuardTest`（`kernel-api` 框架无关、Controller 不直连持久化、`/api/v1` 写接口必须 `@AuditAction`、前端只通过 `@plugento/ui`）、`ModuleRegistryTest`（可选模块能力/依赖校验）会随测试自动运行，必须保持通过；新增可选模块按 `PlatformModule` + `AgentExecutionPort`/Hook 方式接入，不在核心主流程写模块 if 分支。

## 3. 测试与验证命令

```bash
# 后端测试（从仓库根目录执行；测试库连接只放 backend/config/test-db.local.env，勿提交）
./scripts/test-db.sh mvn -B -pl plugento-app -am test

# 仅受影响测试
./scripts/test-db.sh mvn -B -pl plugento-app -am test -Dtest=AdminApiIntegrationTest,ChatFlowIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false

# 后端打包
cd backend && mvn -B -DskipTests package

# 前端构建
cd frontend && pnpm -r build

# TS 插件 SDK 测试
cd sdk/plugin-sdk-ts && node --test test/plugin.test.mjs
```

- 测试数据库约定：**不动本机 MySQL 服务**，用服务器上的测试实例（库名以 `_test`/`_e2e` 结尾）；远程测试库共享，**同一时刻只跑一轮**；本机地址会自动派生独占库并清理。详见 [spec/operations/testing-and-delivery.md](spec/operations/testing-and-delivery.md)。
- CI（`.github/workflows/ci.yml`）两个 job：`backend`、`frontend`；推送后应确认 CI 为绿色，失败时优先排查（历史案例：JWT 同秒相同 → 加 `jti`，见 [ADR-0007](spec/adr/ADR-0007-jwt-jti.md)）。
- 测试依赖：Python 3.12 + `openpyxl==3.1.5`。

## 4. Git、部署与协作

- 提交信息风格：`feat:`、`fix:`、`docs:`、`style:`、`refactor:`、`chore:`；一次提交聚焦一个主题，代码与 `spec/` 同步。
- 提交/推送按用户授权执行；**不自行发版、不打 tag、不创建 Release、不 force push**。
- 部署只到运维指定的当前服务器（quick-server 别名；旧服务器已停用不再同步）；地址、端口、账号、口令、服务器路径只存在运维本机/服务器，不入库、不写入本说明。
- 不修改/提交 `.openidea/`、`.openviking/`、`.codegraph/`、`.secrets/`、`.tmp-*` 等本地目录；不擅自改本地仓库文件夹名（`F:\Paideia` 改名暂缓，由用户决定）。
- 部署前确认 `mvn package` 成功且 jar 大小合理；部署后做健康检查与关键页面自测，且测试数据/凭据不得回写仓库。

## 5. 相关入口

- 元仓库总览：[spec/README.md](spec/README.md)
- 产品概览：[spec/product/overview.md](spec/product/overview.md)
- 架构总览：[spec/architecture/overview.md](spec/architecture/overview.md)
- ADR 索引：[spec/adr/README.md](spec/adr/README.md)
- 插件开发指南：[docs/plugin-development.md](docs/plugin-development.md)
