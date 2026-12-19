# 11 · 需求清单与可追溯矩阵

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19
> 目的：把“能力需求 → 规格 → 实现 → 测试 → ADR”串起来，避免规格与代码脱节。新增能力必须分配 `REQ-<域>-<NN>` 编号并在本表登记。

## 1. 约定

- **编号**：`REQ-<域>-<两位序号>`；域包括 AUTH、SLOT、EXT、AGENT、SKILL、RUN、TOOL、FILE、AUDIT、TRACE、OTLP、ADMIN、UI、SDK、OPS、DOC。
- **状态**：`已实现`（rc.1 代码与测试/自测验证）｜`部分`（主路径完成但有明确缺口）｜`计划`（Roadmap 候选，未实现）｜`延后`（明确不在当前阶段）。
- **条目粒度**：一条需求 = 一个可验证的用户/系统能力，不写成实现任务。
- **变更规则**：实现新需求时，在特性规格中引用/新增 REQ 编号，完成后更新状态与验证列；推翻或删除需求时保留编号并标记 `废弃`，不静默删除。

## 2. rc.1 需求与追溯

| 编号 | 需求（可验证能力） | 状态 | 规格 / ADR | 实现锚点（类/路径） | 自动化或验证 |
| --- | --- | --- | --- | --- | --- |
| REQ-AUTH-01 | 用户可用本地账号登录、刷新、登出、获取当前身份；非管理员访问管理端路径返回 403 | 已实现 | 03、08 | `AuthController`、`AuthFilter`、`LocalAccountService` | `AdminApiIntegrationTest`、`ChatFlowIntegrationTest` |
| REQ-AUTH-02 | Refresh token 只存哈希、每次刷新轮换；旧 token 重放吊销整条 family；access token 含随机 `jti` | 已实现 | 02、08；ADR-0007 | `LocalAccountService`、`JwtTokenService` | `ChatFlowIntegrationTest`（刷新后 token 不同）、`AdminApiIntegrationTest` |
| REQ-SLOT-01 | 14 个槽位均有契约、默认实现与可选替代实现，可查询与切换绑定；模块依赖受门禁约束 | 已实现 | 01、06；ADR-0001 | `SlotRegistry`、`BuiltinExtensionsConfiguration`、`SlotAdminService` | `ModularityTest`、`AdminApiIntegrationTest` |
| REQ-EXT-01 | 工具插件按 `plugin.json` 校验并加载；`community` 信任等级所有工具必须人工确认 | 已实现 | 06 | `ExtensionManager`、`McpToolProvider`、`StdioMcpHost` | `CommunityPluginTrustTest`、`McpToolProviderTest`、`ExtensionManifestBuilderTest` |
| REQ-EXT-02 | 管理端可安装 zip（≤20MB、防路径逃逸）、启停、查版本历史并回滚、查看日志与健康状态 | 已实现 | 03、06 | `ExtensionAdminController`、`ExtensionAdminService`、`ExtensionInstallService` | `AdminApiIntegrationTest` + 浏览器自测 |
| REQ-EXT-03 | 扩展配置按 schema 展示；secret 用 `SecretBox` 加密、不回显；以 `PLUGENTO_CONFIG_<key>` 注入插件进程；保存后懒重连生效 | 已实现 | 06、08；ADR-0008 | `ExtensionAdminService`、`SecretBox`、`ExtensionConfigResolver`、`ToolRegistry.resetProvider` | `AdminApiIntegrationTest` |
| REQ-AGENT-01 | 工作区可维护多个 Agent（图标、分类、提示词、模型、技能组合、默认/启停）；会话可绑定 Agent，缺省用默认 Agent | 已实现 | 02、05；ADR-0002 | `AgentProfileService`、`ChatService`、`SessionController` | `AdminApiIntegrationTest`、`ChatFlowIntegrationTest` |
| REQ-AGENT-02 | Agent 市场提供 5 个模板安装；管理员可上传图标（≤1MB、magic 校验）并公开缓存读取 | 已实现 | 03、04、05；ADR-0002、ADR-0003 | `AgentProfileService`、`AgentIconController`、`@plugento/ui` `AgentIcon` | `AdminApiIntegrationTest` + 浏览器自测 |
| REQ-SKILL-01 | 技能列表合并插件技能与工作区自定义技能；技能市场提供 5 个模板与 CRUD | 已实现 | 02、03、05；ADR-0002 | `SkillAdminService`、`ChatService`、`SkillAdminController` | `AdminApiIntegrationTest`、`ChatFlowIntegrationTest` |
| REQ-SKILL-02 | Run 启动时合并 Agent 绑定技能与本次临时技能并去重注入系统提示词 | 已实现 | 05 | `ChatService.buildSkillPrompt` | `ChatFlowIntegrationTest` |
| REQ-RUN-01 | 会话列表分页；创建会话、发起 Run、查询状态、取消；SSE 推送增量/工具/确认/产物事件 | 已实现 | 02、03 | `SessionController`、`RunController`、`ChatService`、`RunEventHub`、`HarnessEngine` | `ChatFlowIntegrationTest`、`ExcelReconcilePocTest` |
| REQ-RUN-02 | 需要确认的工具调用进入 `WAITING_CONFIRMATION`；确认/拒绝/取消幂等并写审计 | 已实现 | 02、03、07；ADR-0004 | `ConfirmationGate`、`ChatService`、`RunController` | `ChatFlowIntegrationTest`、`CommunityPluginTrustTest` |
| REQ-TOOL-01 | 工具调用经策略判定；MCP 工具可列出与执行；产物写入 `PLUGENTO_ARTIFACT_DIR` 并登记、可下载 | 已实现 | 01、06 | `ToolGatewayImpl`、`McpToolProvider`、`ArtifactCollector` | `ExcelReconcilePocTest`、`McpToolProviderTest` |
| REQ-FILE-01 | 登录用户可上传附件并仅由所有者下载文件/产物 | 已实现 | 02、03、08 | `FileController`、`LocalFileStorage`、`FileMapper` | `AdminApiIntegrationTest` / `ExcelReconcilePocTest`（上传链路） |
| REQ-AUDIT-01 | 登录/登录失败/刷新/刷新失败/登出与所有 `@AuditAction` 写操作均写入审计，分页可查 | 已实现 | 02、03、07；ADR-0004 | `AuditLogInterceptor`、`AuthController`、`AuditLogService` | `AdminApiIntegrationTest`、`ChatFlowIntegrationTest` |
| REQ-AUDIT-02 | 审计记录脱敏请求参数与 before/after 变更差异并截断；详情含错误与 UA；与运行追踪互链 | 已实现 | 03、04、07 | `AuditRequestCachingFilter`、`WebAuditSupport`、`AuditChanges`、管理端审计/运行抽屉 | `AdminApiIntegrationTest` + 浏览器自测 |
| REQ-TRACE-01 | Run 的 LLM/工具步骤异步写入 `trace_runs/trace_spans/trace_events`；热路径只入队；Redis Streams 消费、批量写入；无 Trace 数据时回退旧 `run_steps` | 已实现 | 02、07；ADR-0005 | `TraceRecorderImpl`、`RedisStreamTraceTransport`、`TraceWorker`、`TraceStoreWriter`、`TraceQueryService` | `ChatFlowIntegrationTest`、`TraceIntegrationTest` |
| REQ-TRACE-02 | Trace 数据按 7 天原始摘要/事件、30 天 span、90 天 run 摘要定时清理 | 已实现 | 02、07；ADR-0005 | `TraceRetentionService`、`TraceRetentionScheduler` | `TraceIntegrationTest`（清理用例） |
| REQ-TRACE-03 | 采样开启时健康成功 span 按 trace_id 哈希采样；Run 摘要、关键事件与非 SUCCESS span 必留 | 已实现 | 07；ADR-0006 | `TraceRecorderImpl`、`TraceProperties` | `TraceIntegrationTest`（采样用例） |
| REQ-OTLP-01 | 对外支持 OTLP/HTTP JSON、Protobuf 与 gRPC；Bearer/`x-api-key`/gRPC metadata 鉴权；映射 `gen_ai.*` 与 `plugento.*` 属性 | 已实现（gRPC 公网待防火墙放行） | 03、07、08；ADR-0005、ADR-0006 | `TraceOtlpController`、`TraceOtlpIngestor`、gRPC `TraceService` | `TraceIntegrationTest`、`TraceGrpcIntegrationTest` + 生产 smoke |
| REQ-OTLP-02 | `GET /admin/runs/{runId}/trace` 返回 traceId/run/steps/events/auditLogs；管理端运行详情三 Tabs（瀑布/事件/审计）并可互链 | 已实现 | 03、04、07；ADR-0006 | `AdminRunController`、`TraceQueryService`、管理端 `App.tsx` | `AdminApiIntegrationTest`、`TraceIntegrationTest` + 浏览器自测 |
| REQ-ADMIN-01 | 管理端 4 组 9 页分组导航；所有列表统一 `PagedTable`（10/20/50、总数、跳页）与新 `PageResult` 分页 | 已实现 | 03、04；ADR-0004 | `frontend/packages/ui` `PagedTable`、`frontend/apps/admin`、各 `*Controller` | `AdminApiIntegrationTest` + 前端构建 + 浏览器自测 |
| REQ-UI-01 | `@plugento/ui` 统一导出开源组件并维护白蓝主题 token、`PagedTable`、`AgentIcon`；业务应用不直接依赖 antd | 已实现 | 04；ADR-0003 | `frontend/packages/ui/src/theme.tsx`、`styles/base.css`、`index.tsx` | `pnpm -r build` + 浏览器自测 |
| REQ-SDK-01 | 提供 Python/TS/Java 插件 SDK、Java 扩展 SDK、渠道 SDK、UI 协议与 `@plugento/plugin-ui` 宿主、ACP 外部 Harness 适配 | 已实现 | 01、06 | `sdk/*`、`plugento-extension-sdk-java`、`frontend/packages/plugin-ui`、`AcpHarnessEngine` | TS SDK `node --test`、Python/Java 编译检查、`AcpHarnessEngineTest`、`ExtensionManifestBuilderTest` |
| REQ-OPS-01 | 后端集成测试（真实 MySQL/插件）、前端构建、SDK 检查在 CI 自动执行；仓库无真实敏感信息 | 已实现 | 09；ADR-0004、ADR-0007 | `.github/workflows/ci.yml`、`scripts/test-db.sh`、`scripts/spec-check.py` | CI 三个 job + 本地测试命令 |
| REQ-DOC-01 | `spec/` 元仓库含宪章、规格、ADR、流程模板、实现日志、变更记录、质量属性、需求追踪、Roadmap、参考与自动化校验，并强制随需求更新 | 已实现 | README、CONSTITUTION、process/*；ADR-0009、ADR-0010 | `spec/`、`AGENTS.md`、`CHANGELOG.md`、`scripts/spec-check.py` | `python scripts/spec-check.py` + CI docs job |

## 3. 计划 / 延后需求（同步 Roadmap）

| 编号 | 需求 | 状态 | 目标版本（候选） | 验收标准（摘要） |
| --- | --- | --- | --- | --- |
| REQ-OPS-02 | 建立压测脚本、性能基线与 SLO，并据结果调优采样率 | 计划 | `0.0.1-rc.2` | 脚本入库；覆盖平台/端到端与 50/200/500 活跃 Run；基线与阈值写入 10 号文档与 ADR |
| REQ-UI-02 | 前端自动化测试（至少核心路径 E2E 冒烟） | 计划 | `0.0.1-rc.2/rc.3` | 登录、会话、确认卡、管理端列表分页与审计详情可自动回归 |
| REQ-TRACE-04 | Trace 详情支持多层 span 树（`parent_span_id`） | 计划 | `0.0.1-rc.3` | 外部 OTLP 多 span 正确组装为树并展示；接口兼容现有字段 |
| REQ-AUDIT-03 | 审计日志归档/保留策略 | 计划 | `0.0.1-rc.3` | 明确保留期、归档方式与恢复/查询接口，更新 02/07/08 |
| REQ-EXT-04 | 远程插件市场与签名/来源校验 | 延后 | 0.0.1 之后 | 设计签名、审核、来源信任模型并经 ADR 拍板 |
| REQ-TRACE-05 | 周期 pending reaper 与追踪指标导出 | 计划 | `0.0.1-rc.2` | pending 超时重领有周期任务；丢弃/延迟可观测 |

## 4. ADR → 需求反查

| ADR | 关联需求 |
| --- | --- |
| [ADR-0001](adr/ADR-0001-microkernel-slots-and-sdks.md) | REQ-SLOT-01、REQ-EXT-01、REQ-SDK-01 |
| [ADR-0002](adr/ADR-0002-multi-agent-and-marketplace.md) | REQ-AGENT-01、REQ-AGENT-02、REQ-SKILL-01、REQ-SKILL-02 |
| [ADR-0003](adr/ADR-0003-clean-white-blue-enterprise-ui.md) | REQ-UI-01、REQ-AGENT-02 |
| [ADR-0004](adr/ADR-0004-pagination-and-audit-center.md) | REQ-ADMIN-01、REQ-AUDIT-01、REQ-AUDIT-02、REQ-RUN-02 |
| [ADR-0005](adr/ADR-0005-agent-run-tracing-mvp.md) | REQ-TRACE-01、REQ-TRACE-02、REQ-OTLP-01 |
| [ADR-0006](adr/ADR-0006-otlp-protobuf-grpc-sampling-trace-ui.md) | REQ-TRACE-03、REQ-OTLP-01、REQ-OTLP-02 |
| [ADR-0007](adr/ADR-0007-jwt-jti.md) | REQ-AUTH-02 |
| [ADR-0008](adr/ADR-0008-extension-config-env-injection.md) | REQ-EXT-02、REQ-EXT-03 |
| [ADR-0009](adr/ADR-0009-spec-meta-repo.md) | REQ-DOC-01 |
| [ADR-0010](adr/ADR-0010-align-spec-repo-with-industry-practices.md) | REQ-DOC-01、REQ-OPS-01 |

## 5. 测试 → 需求覆盖

| 测试 / 检查 | 主要覆盖需求 |
| --- | --- |
| `AdminApiIntegrationTest` | AUTH-01、SLOT-01、EXT-02、EXT-03、AGENT-01、AGENT-02、SKILL-01、AUDIT-01、AUDIT-02、OTLP-02、ADMIN-01、FILE-01 |
| `ChatFlowIntegrationTest` | AUTH-01、AUTH-02、RUN-01、RUN-02、SKILL-02、AUDIT-01、TRACE-01 |
| `CommunityPluginTrustTest` | EXT-01、RUN-02 |
| `ExcelReconcilePocTest` | RUN-01、TOOL-01、FILE-01 |
| `TraceIntegrationTest` | TRACE-01、TRACE-02、TRACE-03、OTLP-01 |
| `TraceGrpcIntegrationTest` | OTLP-01 |
| `ModularityTest` / `MigrationVersionFormatTest` | SLOT-01、REQ-DOC-01（迁移格式） |
| `McpToolProviderTest` / `ExtensionManifestBuilderTest` / `OpenAiCompatibleModelProviderTest` / `AcpHarnessEngineTest` | EXT-01、TOOL-01、SDK-01 |
| `pnpm -r build` + TS/Python/Java SDK 检查 | UI-01、SDK-01、ADMIN-01 |
| `python scripts/spec-check.py` + CI docs job | DOC-01、OPS-01 |
| 浏览器自测（部署后） | AGENT-02、EXT-02、ADMIN-01、AUDIT-02、OTLP-02、UI-01、REQ-RUN-01/02 界面表现 |
