# 实现过程日志（Implementation Log）

> 每个需求/迭代完成后在此追加一条记录：日期、需求摘要、关键改动、验证方式、关联提交。新记录追加在末尾（最新在上方的版本索引保持更新）。

## 快速索引

| 日期 | 迭代 | 提交 | 结果 |
| --- | --- | --- | --- |
| 2026-12-18 | 初始化 + Step 0/1 | `ea563f7d`、`67d9c50e` | 后端骨架、认证、流式会话 |
| 2026-12-18 | 最小工作台前端 | `150ac34a` | 登录 + 流式聊天页 |
| 2026-12-18 | Excel 对账 POC + 管理闭环 + SDK + ACP | `99d7f06f` | POC 跑通 |
| 2026-12-18 | 公共工具与前端共享包抽取 | `0446fe9d` | 模块边界/复用 |
| 2026-12-18 | 组件库采用 AntD 6 / AntD X 2 / ProComponents 3 | `b1119fa0` | `@plugento/ui` |
| 2026-12-18 | 统一分页 + 管理端操作日志中心 | `c800e477` | 分页/审计 |
| 2026-12-18 | rc.1 缺口补齐（槽位/扩展生命周期/SDK 等） | `eb531feb` | rc.1 功能面 |
| 2026-12-19 | 扩展配置注入 + 会话分页 + CI | `51e2f10f` | 配置生效/CI 绿 |
| 2026-12-19 | JWT `jti` 修复 | `fe6ace7b` | CI 失败修复 |
| 2026-12-19 | 多 Agent 市场 + 技能组合 + 槽位可视化 | `e66d38b7` | 多 Agent |
| 2026-12-19 | 玻璃拟态主题（后被取代） | `f9195788` | 被否决 |
| 2026-12-19 | 白蓝企业风重写 + Agent 图标上传 | `08bf4117` | 当前 UI 基线 |
| 2026-12-19 | 审计增强（认证事件/请求参数/变更差异） | `de9690e1` | 审计闭环 |
| 2026-12-19 | 运行追踪调研与决策记录 | `887f5444`、`c5d1c27f` | 专题拍板 |
| 2026-12-19 | 运行追踪 MVP（异步管线/OTLP/保留） | `3f0a93fb` | 追踪落地 |
| 2026-12-19 | OTLP Protobuf/gRPC + 采样 + Trace UI | `90589d9c` | 追踪增强 |
| 2026-12-19 | `spec/` 元仓库建立 | `95897e91` | 规格真源 |
| 2026-12-19 | 元仓库对齐业界实践（宪章/质量/追溯/Roadmap/Changelog/spec-check） | 本提交 | 结构优化 |

---

## 2026-12-18 · 项目初始化与 Step 0/1

- 提交：`ea563f7d`（初始化工作区与架构笔记）、`67d9c50e`（Step 0 骨架 + Step 1 内核/认证/流式聊天后端）
- 关键改动：确立 Plugento 微内核方向；Maven 多模块骨架；账号/工作区/成员与 JWT + refresh 认证；会话、消息、Run、事件流（SSE）基础；槽位契约与内置实现雏形；Flyway 初始迁移。
- 验证：模块编译与测试通过。
- 规格映射：[01-architecture.md](../01-architecture.md)、[02-domain-data-model.md](../02-domain-data-model.md)、[08-security-and-config.md](../08-security-and-config.md)

## 2026-12-18 · 最小工作台前端

- 提交：`150ac34a`
- 关键改动：`apps/web` 最小登录与流式聊天界面，`packages/core` 提供 API/SSE 客户端。
- 验证：前端构建通过，手动登录/对话自测。
- 规格映射：[04-frontend-ux.md](../04-frontend-ux.md)

## 2026-12-18 · Excel 对账 POC、管理闭环、插件 SDK 与 ACP

- 提交：`99d7f06f`
- 关键改动：`plugins/excel`（读写 xlsx/csv、两表比对、生成差异表、技能 `excel-reconcile`）与 `plugins/text-tools`、`plugins/_template`；Python 插件 SDK；管理端雏形（扩展/槽位/模型/成员/运行/用量）；工具确认与 Artifacts 收集；ACP Harness 适配；`ExcelReconcilePocTest`、`ChatFlowIntegrationTest` 等。
- 验证：POC 集成测试通过（真实 MySQL + Python 插件进程）。
- 规格映射：[05-agents-skills-marketplace.md](../05-agents-skills-marketplace.md)、[06-extensions-slots-sdk.md](../06-extensions-slots-sdk.md)

## 2026-12-18 · 公共工具与前端共享包抽取

- 提交：`0446fe9d`
- 关键改动：抽取 `plugento-common`（`Json`/`Digests`/`Texts`/`Errors`/`Numbers`/`AuditChanges`）与前端 `packages/core`、`packages/ui` 共享包；`ModularityTest` 约束模块依赖。
- 验证：全部后端测试与前端构建通过。
- 规格映射：[01-architecture.md](../01-architecture.md)

## 2026-12-18 · 组件库升级为 AntD 6 / AntD X 2 / ProComponents 3

- 提交：`b1119fa0`
- 关键改动：`@plugento/ui` 二次导出 Ant Design 6、Ant Design X 2、ProComponents 3；业务应用改为只从 `@plugento/ui` 导入；中文 locale。
- 验证：`pnpm -r build` 通过；管理端/工作台回归。
- 规格映射：[04-frontend-ux.md](../04-frontend-ux.md)

## 2026-12-18 · 统一分页与管理员操作日志中心

- 提交：`c800e477`
- 关键改动：后端 `PageQuery`/`PageResult` 统一分页（默认 1/10，最大 100）；前端 `PagedTable`（10/20/50、总数、跳页）；`audit_logs` 表与 `@AuditAction` / `AuditLogInterceptor` / `AuditLogService`；管理端「操作日志」页与分页列表统一。
- 验证：`AdminApiIntegrationTest` 等通过；页面分页自测。
- 规格映射：[03-api-spec.md](../03-api-spec.md)、[04-frontend-ux.md](../04-frontend-ux.md)、[07-audit-and-tracing.md](../07-audit-and-tracing.md)；决策 [ADR-0004](../adr/ADR-0004-pagination-and-audit-center.md)

## 2026-12-18 · rc.1 缺口补齐

- 提交：`eb531feb`
- 关键改动：14 个槽位全部有契约与默认实现（EXECUTOR/POLICY 多实现）；扩展生命周期（zip 安装/版本归档/回滚/健康/日志）；自定义技能 CRUD；用量统计汇总与明细；运行记录与步骤；Java 扩展 SDK 与多语言 SDK 完善。
- 验证：后端集成测试、前端构建、SDK 检查通过；部署后浏览器自测。
- 规格映射：[01-architecture.md](../01-architecture.md)、[06-extensions-slots-sdk.md](../06-extensions-slots-sdk.md)

## 2026-12-19 · 扩展配置注入、会话分页与 CI

- 提交：`51e2f10f`
- 关键改动：`extension_configs` + `SecretBox` 加密 secret；`plugin.json.config` schema 校验；`PLUGENTO_CONFIG_<key>` 注入插件进程；保存配置后 `ToolRegistry.resetProvider` 懒重建连接；工作台会话列表统一分页；`.github/workflows/ci.yml` 建立（后端 MySQL 8 服务 + 前端/多语言 SDK 检查）。
- 验证：`AdminApiIntegrationTest` / `ExcelReconcilePocTest` 等通过；CI 跑通。
- 规格映射：[06-extensions-slots-sdk.md](../06-extensions-slots-sdk.md)、[09-testing-and-delivery.md](../09-testing-and-delivery.md)；决策 [ADR-0008](../adr/ADR-0008-extension-config-env-injection.md)

## 2026-12-19 · 修复 CI：JWT 增加 jti

- 问题：CI 中 `ChatFlowIntegrationTest` 失败，刷新后的 access token 与旧 token 相同（同秒签发）。
- 提交：`fe6ace7b`
- 关键改动：`JwtTokenService` 增加随机 `jti`（UUID）。
- 验证：目标测试通过；CI ensure 绿；决策记录 [ADR-0007](../adr/ADR-0007-jwt-jti.md)。

## 2026-12-19 · 多 Agent 市场、技能组合与槽位可视化

- 提交：`e66d38b7`
- 关键改动：`agent_profiles` 增 `category`/`icon`/`skill_keys_json`（迁移 `V20261219120000__agent_market.sql`、`V20261219160000__agent_icon.sql`）；`AgentProfileService` 5 个官方模板；`skills` 表与 `SkillAdminService` 5 个技能模板；会话绑定 Agent、运行合并 Agent 技能 + 临时技能去重注入；`/api/v1/agents` 工作台可用 Agent；管理端导航按 4 组 9 页重构、槽位 4 组中文卡片拖拽切换；`/api/v1/admin/skills` CRUD 与模板。
- 验证：`AdminApiIntegrationTest` 等通过；前端构建；部署后自测多 Agent 与槽位拖拽。
- 规格映射：[05-agents-skills-marketplace.md](../05-agents-skills-marketplace.md)、[04-frontend-ux.md](../04-frontend-ux.md)；决策 [ADR-0002](../adr/ADR-0002-multi-agent-and-marketplace.md)

## 2026-12-19 · 玻璃拟态主题（已废弃）

- 提交：`f9195788`
- 说明：按用户初次要求尝试蓝白玻璃拟态主题；评审后用户否决，随后被 `08bf4117` 整体替换。保留提交仅作历史记录，[ADR-0003](../adr/ADR-0003-clean-white-blue-enterprise-ui.md) 记录了否决原因。

## 2026-12-19 · 简约白蓝企业主题与 Agent 图标上传

- 提交：`08bf4117`
- 关键改动：`theme.tsx` token 与 `base.css` 重写为白蓝简约企业风；`PlugentoProvider` 统一主题与 zh_CN locale；`POST /api/v1/agent-profiles/icon`（magic 校验、1MB 上限、存储 `data/files/agent-icons`）+ 公开读取 `GET /api/v1/agent-icons/{fileName}`（缓存 + `nosniff`）；`AgentIcon` 组件图片/emoji 回退；管理端与工作台接入图标上传/展示。
- 验证：`pnpm -r build`；`AdminApiIntegrationTest`；部署后浏览器自测 Agent 图标上传与整体界面。
- 规格映射：[04-frontend-ux.md](../04-frontend-ux.md)、[05-agents-skills-marketplace.md](../05-agents-skills-marketplace.md)、[03-api-spec.md](../03-api-spec.md)；决策 [ADR-0003](../adr/ADR-0003-clean-white-blue-enterprise-ui.md)

## 2026-12-19 · 审计增强：认证事件、请求参数与变更差异

- 提交：`de9690e1`
- 关键改动：迁移 `V20261219180000__audit_details.sql` 增 `audit_logs.request_json/changes_json`；`AuditRequestCachingFilter`（JSON 64KB 缓存）；`WebAuditSupport` 脱敏/截断；`AuditChanges` ThreadLocal 记录 before/after；`AuthController` 显式记录 login/login.failed/refresh/refresh.failed/logout（`workspace_id=0`）；`run.start` 补齐 `targetId=runId`；管理端操作日志筛选与详情抽屉。
- 验证：`AdminApiIntegrationTest`、`ChatFlowIntegrationTest` 等通过；部署后浏览器自测审计详情。
- 规格映射：[07-audit-and-tracing.md](../07-audit-and-tracing.md)、[03-api-spec.md](../03-api-spec.md)

## 2026-12-19 · Agent 运行追踪专题调研与方案拍板

- 提交：`887f5444`、`c5d1c27f`
- 关键改动：`.agent/topics/agent-run-tracing.md` 调研 Langfuse / Arize Phoenix / OpenTelemetry GenAI SemConv / OpenInference / Opik 等；形成高并发设计（热路径只入队、状态与 Trace 拆分、Redis Streams、批量写入、摘要截断、采样与分级保留、OTLP 兼容）与压测方案；绘制技术架构图与业务流程图；拍板 7/30/90 保留、OTLP 对外、Redis 队列、MySQL 先行。
- 验证：文档评审（用户逐项确认）。
- 规格映射：[07-audit-and-tracing.md](../07-audit-and-tracing.md)、`diagrams/agent-run-tracing-*.svg`

## 2026-12-19 · 运行追踪 MVP 落地

- 提交：`3f0a93fb`
- 关键改动：迁移 `V20261219200000__trace_store.sql`（`trace_runs`/`trace_spans`/`trace_events`）；`TraceJdbc` 独立 Hikari；`TraceRecorderImpl` 入队背压丢弃计数；`RedisStreamTraceTransport`（XADD/Consumer Group/XAUTOCLAIM/XACK/XTRIM）与 `MemoryTraceTransport`；`TraceWorker` 虚拟线程批量消费 + `TraceStoreWriter` `INSERT IGNORE`/UPSERT（200/批）；`ChatService`/`ToolGatewayImpl` 改发 span/event，不再同步写 `run_steps`；`TraceQueryService` 优先 span、回退 `run_steps`；`TraceRetentionService` + 调度（7/30/90）；OTLP `POST /v1/traces` JSON + API Key 鉴权；依赖版本固定（`protobuf-java.version` 4.36.2、`grpc.version` 1.86.0）。
- 验证：新增 `TraceIntegrationTest`、`TraceGrpcIntegrationTest`（后续增强补齐）；`ChatFlowIntegrationTest` 等待异步 Trace 落库；生产部署接入 Redis 后 Stream 正常消费。
- 规格映射：[07-audit-and-tracing.md](../07-audit-and-tracing.md)、[02-domain-data-model.md](../02-domain-data-model.md)；决策 [ADR-0005](../adr/ADR-0005-agent-run-tracing-mvp.md)

## 2026-12-19 · OTLP Protobuf/gRPC、采样与 Trace 详情 UI

- 提交：`90589d9c`
- 关键改动：
  - `POST /v1/traces` 支持 `application/json` 与 `application/x-protobuf`；gRPC `TraceService.export` 默认 4317（`0` 关闭），共用 `TraceOtlpIngestor`；鉴权支持 Bearer 与 `x-api-key`；
  - 采样：`sampling-enabled=true`、`sampling-rate=0.2`，`trace_id` 哈希确定性 Head 采样，Run 摘要/关键事件/非 SUCCESS span 必留，`sampledOutCount()` 计数；
  - `GET /api/v1/admin/runs/{runId}/trace` 返回 `traceId/run/steps/events/auditLogs`；
  - 管理端运行详情升级 820px 抽屉三 Tabs（步骤瀑布图+时间线、事件、审计日志）；审计详情与运行追踪互链；
  - nginx 增加 `/v1/traces` 反代；生产环境变量配置 Redis DB、OTLP key、采样参数与 gRPC 端口。
- 验证：`TraceIntegrationTest` 4 项（OTLP JSON、Protobuf、采样、清理）与 `TraceGrpcIntegrationTest` 通过；全量 13 个 app 集成测试通过；前端 `pnpm -r build`；生产 smoke：外部 JSON 上报（采样成功 span 不入库/未命中丢弃，失败 span 保留，错误 key 401）、管理端 Trace Tabs 渲染、gRPC 4317 监听。
- 规格映射：[07-audit-and-tracing.md](../07-audit-and-tracing.md)、[03-api-spec.md](../03-api-spec.md)、[08-security-and-config.md](../08-security-and-config.md)、[09-testing-and-delivery.md](../09-testing-and-delivery.md)；决策 [ADR-0006](../adr/ADR-0006-otlp-protobuf-grpc-sampling-trace-ui.md)

## 2026-12-19 · 建立 `spec/` 元仓库与同步规则

- 提交：`95897e91`（`docs: establish spec meta-repo and design documentation`）
- 需求：把设计、API、领域、前端、扩展、审计追踪、安全配置、测试交付、ADR、实现过程统一沉淀为元仓库，并规定以后每个需求都要同步更新。
- 关键改动：新增 `spec/`（`MANIFEST.yaml`、`README.md`、`glossary.md`、`00`–`09`、`adr/` 9 份 ADR、`process/` 3 份、`diagrams/` 4 张 SVG）；新增根 `AGENTS.md` 长期规则；根 `README.md` 增加 `spec/` 入口并修正过期的追踪/运行详情描述。
- 验证：文档内相对链接检查；表/接口/环境变量/测试清单与代码及迁移逐项核对；敏感信息扫描（无服务器地址、账号、口令、密钥、真实连接串）；纯文档变更不需要重跑测试与部署。
- 规格映射：全部；决策 [ADR-0009](../adr/ADR-0009-spec-meta-repo.md)

## 2026-12-19 · 对齐业界实践优化 `spec/` 元仓库

- 需求：用户询问当前 `spec/` 是否是传统意义上的“源仓库”，要求联网调研业界常见组成后再修改优化。
- 调研结论（详见 [REFERENCES.md](../REFERENCES.md)）：传统规格/源仓库通常包含项目宪章（Spec Kit `constitution`）、系统规格与架构（arc42 12 节）、ADR（MADR：状态/日期/决策者、备选方案、后果、确认方式）、特性提案（Rust RFC / Kubernetes KEP 的 Motivation/Goals/Non-Goals/Test Plan/Graduation Criteria/Unresolved Questions/Prior art）、需求可追溯、质量属性与 SLO/风险技术债、Roadmap、Keep a Changelog、Diátaxis 文档分类与 docs-as-code 自动检查（链接/锚点/结构/敏感信息）。
- 关键改动：
  - 新增 [CONSTITUTION.md](../CONSTITUTION.md) 工程宪章（12 条原则与修订程序）。
  - 新增 [10-quality-attributes.md](../10-quality-attributes.md)（质量目标、质量场景、NFR、约束、TD-01…TD-12 风险技术债台账、复核节奏）。
  - 新增 [11-requirements-traceability.md](../11-requirements-traceability.md)（`REQ-<域>-<NN>` 需求编号、rc.1 追溯矩阵、计划/延后需求、ADR 与测试反查）。
  - 新增 [ROADMAP.md](../ROADMAP.md)（rc.2/rc.3 候选、0.0.1 毕业标准、未来探索、明确不做）、[REFERENCES.md](../REFERENCES.md)、根 [CHANGELOG.md](../../CHANGELOG.md)（Keep a Changelog 风格）。
  - 新增 [adr/_template.md](../adr/_template.md)（MADR-lite）与 [ADR-0010](../adr/ADR-0010-align-spec-repo-with-industry-practices.md)，更新 ADR 索引。
  - 新增 [scripts/spec-check.py](../../scripts/spec-check.py)（零依赖）：MANIFEST 清单与 README 导航覆盖、ADR 连续编号/索引/格式、本地链接与标题锚点、标题层级、文档头部与版本口径、敏感扫描、CI 接入检查；在 `.github/workflows/ci.yml` 增加 `docs` job。
  - 升级 [feature-spec-template.md](feature-spec-template.md)（元数据/状态生命周期/REQ 编号/用户故事/风险/推行回滚/可观测/毕业标准/未决问题/DoD）与 [feature-change-checklist.md](feature-change-checklist.md)。
  - 更新 `spec/README.md`（业界要素对照、10 条强制规则、工作流）、`spec/MANIFEST.yaml`、`spec/00`/`01`（arc42 对照）/`09`/`glossary.md`、`AGENTS.md`、根 `README.md`。
- 验证：`python scripts/spec-check.py` 通过（最终计数见提交时输出：Markdown 文件/链接/10 份 ADR）；纯文档 + CI 配置变更，未改业务代码，未重跑后端/前端测试；`docs` job 待推送后由 GitHub Actions 首次执行。
- 规格映射：全部；决策 [ADR-0010](../adr/ADR-0010-align-spec-repo-with-industry-practices.md)

---

## 截至当前的验证基线（`90589d9c` + `95897e91` + `9af1dffa` 文档提交）

- 后端 app 集成测试 13 个通过（`AdminApiIntegrationTest` 1、`ChatFlowIntegrationTest` 1、`CommunityPluginTrustTest` 1、`ExcelReconcilePocTest` 2、`MigrationVersionFormatTest` 1、`ModularityTest` 2、`TraceIntegrationTest` 4、`TraceGrpcIntegrationTest` 1）；其他模块测试（`AcpHarnessEngineTest`、`OpenAiCompatibleModelProviderTest`、`McpToolProviderTest`、`ExtensionManifestBuilderTest`）通过。
- 前端 `pnpm -r build` 通过；TS 插件 SDK `node --test test/plugin.test.mjs` 通过；Python/Java SDK 检查纳入 CI。
- CI 工作流现有三个 job（`backend`、`frontend`、`docs`）；`fe6ace7b` 修复 `jti` 后曾验证为绿色；`3f0a93fb`、`90589d9c` 与本次文档提交的 CI 结果未在本次提交中重新确认（以 GitHub Actions 记录为准）；`docs` job 为本次新增，待推送后首次执行。
- 生产部署状态（不记录地址与凭据）：最新代码已部署并启用 Redis Streams、OTLP HTTP/Protobuf/gRPC 监听、采样 0.2；管理端运行详情 Tabs 与审计互链已自测。

## 待办 / 已知缺口

- 压测脚本、性能基线与 SLO 未建立（Trace 专题第 6 节有方案）；默认采样率待压测调优且暂无管理端配置。
- 前端自动化单测/E2E 未入库；Trace 树形展示、pending 周期 reaper、Trace 独立库迁移说明按需推进。
- gRPC 4317 公网直连需云安全组/防火墙放行（HTTP `/v1/traces` 已通过反向代理对外）。
- 审计日志长期保留策略未定。
