# AGENTS.md · Plugento 仓库协作规则

本文件面向所有 AI Agent 与贡献者，规则与 [spec/README.md](spec/README.md) 一致并具有同等约束力；工程原则以 [spec/CONSTITUTION.md](spec/CONSTITUTION.md) 为准。开始任何工作前先读 `spec/README.md`、`spec/CONSTITUTION.md` 与 `spec/MANIFEST.yaml`，再读与任务相关的 `spec/0X-*.md`。

## 1. 元仓库：`spec/` 是设计与规范真源

- 代码回答“现在怎么运行”；`spec/` 回答“为什么这样设计、契约是什么、哪些决策已拍板、以后改需求同步哪里”。
- 事实源优先级：**已推送代码/迁移/测试 > `spec/` > `.agent/` 笔记 > 提交历史**。发现不一致时以代码为准并立即补齐 `spec/`；若需求先行，则先改 `spec/`/ADR 再写代码。
- `.agent/notes`、`.agent/topics` 是过程笔记与专题调研，可保留探索内容；最终结论必须沉淀进 `spec/`。

### 1.1 强制同步规则（每个需求 / 修复 / 重构都必须遵守）

1. **代码与 `spec/` 同一提交更新**：不允许只有代码没有规格同步的提交。
2. **按变更面映射文档**：

   | 变更内容 | 必须更新的文档 |
   | --- | --- |
   | 模块/依赖/槽位/装配/部署拓扑 | [spec/01-architecture.md](spec/01-architecture.md) |
   | 表/列/索引/迁移/状态机/保留策略 | [spec/02-domain-data-model.md](spec/02-domain-data-model.md) |
   | REST/SSE/OTLP 接口、DTO、分页、鉴权、错误码 | [spec/03-api-spec.md](spec/03-api-spec.md) |
   | 前端页面/导航/组件库/主题 token/交互 | [spec/04-frontend-ux.md](spec/04-frontend-ux.md) |
   | Agent/技能/模板/市场/会话绑定 | [spec/05-agents-skills-marketplace.md](spec/05-agents-skills-marketplace.md) |
   | 插件 manifest/生命周期/配置注入/槽位/SDK | [spec/06-extensions-slots-sdk.md](spec/06-extensions-slots-sdk.md) |
   | 审计/脱敏/运行追踪/采样/保留/OTLP/Trace UI | [spec/07-audit-and-tracing.md](spec/07-audit-and-tracing.md) |
   | 认证授权/密钥加密/上传校验/环境变量 | [spec/08-security-and-config.md](spec/08-security-and-config.md) |
   | 测试/CI/构建/部署/发布 | [spec/09-testing-and-delivery.md](spec/09-testing-and-delivery.md) |
   | 质量目标/非功能需求/质量场景/风险与技术债 | [spec/10-quality-attributes.md](spec/10-quality-attributes.md) |
   | 能力新增、需求状态或验证方式变化 | [spec/11-requirements-traceability.md](spec/11-requirements-traceability.md) |
   | 版本范围/候选/毕业标准 | [spec/ROADMAP.md](spec/ROADMAP.md) |
   | 产品范围/角色/里程碑/系统上下文/术语 | [spec/00-product-overview.md](spec/00-product-overview.md)、[spec/glossary.md](spec/glossary.md) |
   | 对外可见的新增/变更/修复/安全事项 | 根 [CHANGELOG.md](CHANGELOG.md) |
   | 工程原则（宪章） | [spec/CONSTITUTION.md](spec/CONSTITUTION.md)（须经新 ADR 修订） |

3. **有取舍就写 ADR**：架构、数据模型、技术选型、协议、UI 方向、安全边界、保留/采样策略等决策，参考 [spec/adr/_template.md](spec/adr/_template.md) 在 `spec/adr/` 新增 `ADR-XXXX-*.md`（状态/日期/决策者、背景与问题、备选方案、决策、后果、确认方式、参考），并更新 `spec/adr/README.md` 与需求追溯矩阵的 ADR 反查；推翻旧决策用新 ADR 标记 `Supersedes`，不删除旧记录。
4. **实现过程留痕**：完成后在 [spec/process/implementation-log.md](spec/process/implementation-log.md) 追加：日期、需求摘要、关键改动、验证方式、关联提交；新需求先参考 [feature-spec-template.md](spec/process/feature-spec-template.md)（含需求编号、状态生命周期、用户故事、风险、推行/回滚、毕业标准、未决问题）。
5. **图随架构更新**：架构、数据流、追踪流程变化时更新 `spec/diagrams/*.svg`（并在 `spec/MANIFEST.yaml` 登记）。
6. **需求可追溯**：新增能力分配 `REQ-<域>-<NN>` 并在 [spec/11-requirements-traceability.md](spec/11-requirements-traceability.md) 登记规格、实现锚点与验证方式。
7. **清单与版本同步**：按 [feature-change-checklist.md](spec/process/feature-change-checklist.md) 核对；新增文档/ADR/图与版本/日期变化同步 [spec/MANIFEST.yaml](spec/MANIFEST.yaml)、`spec/README.md` 与根 `CHANGELOG.md`。
8. **公开仓库脱敏（红线）**：任何被 Git 跟踪的文件（源码、配置、文档、`spec/`、`CHANGELOG.md`、`.agent/`、提交信息、PR/Issue 正文、截图）一律不得写入真实服务器地址/端口、账号、口令、Token、API Key、私钥、数据库/Redis 连接串。只允许写**环境变量名**与占位符/示例值；真实值只放服务器本机或被 `.gitignore` 忽略的本地文件（`.env.local`、`application-local.yml`、`.secrets/`、`backend/config/test-db.local.env` 等）。提交前扫描 `git diff --cached` 并跑 `spec-check.py`。
9. **版本口径**：当前 `0.0.1-rc.1`，按 `0.0.1-rc.N` 迭代；`spec/MANIFEST.yaml`、`spec/README.md`、文档头与根 `README.md` 保持同步。
10. **自动化校验**：提交前运行 `python scripts/spec-check.py`；推送后确认 CI 三个 job（`backend`、`frontend`、`docs`）为绿色。

### 1.2 每次新需求的工作流

1. 读 `spec/README.md`、`spec/CONSTITUTION.md`、`MANIFEST.yaml` 与相关域文档；在 `spec/process/feature-spec-template.md` 基础上写清元数据（REQ 编号/状态/目标版本）、背景、目标/非目标、接口/数据/权限/审计/追踪/UI/质量、风险与回滚、验收标准、待更新文档清单。
2. 有重大取舍 → 按 `spec/adr/_template.md` 先写 ADR。
3. 实现代码 + 自动化测试；同时更新对应 `spec/` 文档、`11-requirements-traceability.md`、`10-quality-attributes.md`（如涉及）、`ROADMAP.md`（如涉及）与图。
4. 按 `feature-change-checklist.md` 逐项核对，在 `implementation-log.md` 追加记录，在根 `CHANGELOG.md` 记录对外可见变化（如适用）。
5. 运行 `python scripts/spec-check.py` 与相关测试/构建 → 按授权提交、推送；部署后自测（如适用）；确认 CI。

## 2. 工程约定

- **模块边界**：跨模块只 import 对方 `.api.` 包（`plugento-app` 装配豁免）；内核不依赖 builtin；`ModularityTest` 必须通过。
- **简单优先**：选择最小完整方案，复用现有工具/组件/槽位；不做推测性功能；新增抽象需有第二个真实使用场景（详见宪章第三条）。
- **统一分页**：后端列表接口返回 `PageResult{items,total,page,size}`（`PageQuery` 默认 1/10，size ≤100）；前端列表用 `@plugento/ui` 的 `PagedTable` 或统一分页器（10/20/50、总数、跳页）。
- **审计**：写接口加 `@AuditAction`（中文描述）；服务层用 `AuditChanges` 记录 before/after；敏感字段同步加入 `WebAuditSupport` 脱敏；认证类事件在 `AuthController` 显式记录。
- **数据库迁移**：Flyway 文件名 `V<yyyyMMddHHmmss>__desc.sql`（14 位时间戳）；已应用迁移不改，只增；`MigrationVersionFormatTest` 校验。
- **加密与脱敏**：敏感字段用 `SecretBox`（`PLUGENTO_SECRET_KEY` 派生 AES-256-GCM），接口只回显 `hasApiKey`/`configuredSecrets`；审计/日志不出现明文。
- **前端**：业务应用只从 `@plugento/ui` 导入组件（底层 AntD 6 / Ant Design X 2 / ProComponents 3）；主题 token 集中在 `packages/ui/src/theme.tsx` 与 `styles/base.css`；白蓝简约企业风（[ADR-0003](spec/adr/ADR-0003-clean-white-blue-enterprise-ui.md)），不回到玻璃拟态。
- **扩展/插件**：manifest 校验、zip ≤20MB 且防路径逃逸、`community` 信任等级所有工具需确认、插件配置 `PLUGENTO_CONFIG_<key>` 注入且 secret 加密、保存配置后 `ToolRegistry.resetProvider` 重置连接、stderr 环形日志（保留 500 行）。
- **运行追踪**：热路径只入队不阻塞；业务状态与 Trace 库分离；Trace 表保留 7/30/90 天；采样/OTLP 变更需更新 [07-audit-and-tracing.md](spec/07-audit-and-tracing.md) 与 ADR。
- **环境变量**：新增/改名同步 `backend/plugento-app/src/main/resources/application.yml`、[spec/08-security-and-config.md](spec/08-security-and-config.md)、根 `.env.example`（只写名称与占位）。
- **代码质量**：复用现有工具/组件，避免重复造轮子；公共逻辑抽到 `plugento-common` 或共享包；不提交无关重构；已知限制诚实记录到 `10-quality-attributes.md` 技术债台账或 `ROADMAP.md`。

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

# 文档与 spec 元仓库校验（零依赖）
python scripts/spec-check.py
```

- 测试数据库约定：**不动本机 MySQL 服务**，用服务器上的测试实例（库名以 `_test`/`_e2e` 结尾）；远程测试库共享，**同一时刻只跑一轮**；本机地址会自动派生独占库并清理。详见 [spec/09-testing-and-delivery.md](spec/09-testing-and-delivery.md)。
- CI（`.github/workflows/ci.yml`）三个 job：`backend`、`frontend`、`docs`；推送后应确认 CI 为绿色，失败时优先排查（历史案例：JWT 同秒相同 → 加 `jti`，见 [ADR-0007](spec/adr/ADR-0007-jwt-jti.md)）。
- 测试依赖：Python 3.12 + `openpyxl==3.1.5`；`scripts/spec-check.py` 仅用 Python 标准库（3.9+ 可运行）。

## 4. Git、部署与协作

- 提交信息风格：`feat:`、`fix:`、`docs:`、`style:`、`refactor:`、`chore:`；一次提交聚焦一个主题，代码与 `spec/` 同步。
- 提交/推送按用户授权执行；**不自行发版、不打 tag、不创建 Release、不 force push**。
- 部署只到运维指定的当前服务器（quick-server 别名；旧服务器已停用不再同步）；地址、端口、账号、口令、服务器路径只存在运维本机/服务器，不入库、不写入本说明。
- 不修改/提交 `.openidea/`、`.openviking/`、`.codegraph/`、`.secrets/`、`.tmp-*` 等本地目录；不擅自改本地仓库文件夹名（`F:\Paideia` 改名暂缓，由用户决定）。
- 部署前确认 `mvn package` 成功且 jar 大小合理；部署后做健康检查与关键页面自测，且测试数据/凭据不得回写仓库。

## 5. 相关入口

- 元仓库总览：[spec/README.md](spec/README.md) · 工程宪章：[spec/CONSTITUTION.md](spec/CONSTITUTION.md)
- 产品概览：[spec/00-product-overview.md](spec/00-product-overview.md) · 路线图：[spec/ROADMAP.md](spec/ROADMAP.md)
- 质量属性与风险：[spec/10-quality-attributes.md](spec/10-quality-attributes.md) · 需求追溯：[spec/11-requirements-traceability.md](spec/11-requirements-traceability.md)
- ADR 索引：[spec/adr/README.md](spec/adr/README.md) · 决策模板：[spec/adr/_template.md](spec/adr/_template.md)
- 实现日志：[spec/process/implementation-log.md](spec/process/implementation-log.md) · 变更记录：[CHANGELOG.md](CHANGELOG.md)
- 参考资料：[spec/REFERENCES.md](spec/REFERENCES.md) · 插件开发指南：[docs/plugin-development.md](docs/plugin-development.md)
- 校验脚本：[scripts/spec-check.py](scripts/spec-check.py)
