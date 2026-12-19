# Changelog

本项目的显著变更记录在此文件。格式参考 [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/)，版本从 `0.0.1-rc.N` 预发布迭代（尚未正式发版；不自行打 tag/Release）。变更分组使用 `Added / Changed / Deprecated / Removed / Fixed / Security`，日期为 ISO `YYYY-MM-DD`。

## [Unreleased]

### Added
- `spec/` 元仓库新增工程宪章（`CONSTITUTION.md`）、质量属性与风险台账（`10-quality-attributes.md`）、需求追溯矩阵（`11-requirements-traceability.md`）、路线图（`ROADMAP.md`）、参考资料（`REFERENCES.md`）与 ADR 模板（`adr/_template.md`）。
- 新增 `scripts/spec-check.py` 零依赖文档校验脚本（清单/链接/锚点/标题层级/ADR/版本/敏感扫描）并接入 CI `docs` job。
- 新增根 `.env.example`（只含环境变量名与占位符）。

### Changed
- 升级需求规格模板与变更检查清单（需求编号、状态生命周期、风险/回滚、毕业标准、变更记录与自动校验）。
- `spec/README.md`、`AGENTS.md`、根 `README.md` 补充元仓库导航、宪章与自动化校验说明。
- CI 由 2 个 job 扩展为 3 个（`backend`、`frontend`、`docs`）。

## [0.0.1-rc.1] - 2026-12-19

首个 rc 基线：插件化企业 Agent 工作台底座、Excel 对账 POC 与运营治理闭环。

### Added
- **微内核与槽位**：11 个 Maven 模块；14 个能力槽位（HARNESS、MCP_HOST、TOOL_PROVIDER、MODEL_PROVIDER、CONTEXT、CHANNEL、TRIGGER、EXECUTOR、FILE_STORAGE、POLICY、IDENTITY、EXTENSION_SOURCE、TELEMETRY、UI）契约与默认实现；POLICY/EXECUTOR 提供可切换替代实现；`ModularityTest` 约束模块依赖。
- **认证与账号**：本地账号登录/刷新/登出/me、BCrypt 密码、JWT + 刷新令牌哈希链与重用吊销、ADMIN/MEMBER 角色、成员管理。
- **会话与 Run**：会话/消息/Run 状态机、SSE 事件流、工具确认与取消、用量记录、Excel 对账 POC 与 `text-tools` 示例插件。
- **扩展体系**：`plugin.json` 校验、MCP stdio 工具插件与 Streamable HTTP 预留、信任等级确认策略、zip 安装与版本归档/回滚、配置 schema 与 secret 加密、`PLUGENTO_CONFIG_<key>` 注入、stderr 环形日志与健康查询。
- **多 Agent 与市场**：多 Agent Profile（分类、图标、模型、技能组合、默认/启停）、5 个 Agent 模板与 5 个技能模板、技能 CRUD 与合并展示、Agent 图标上传与缓存读取、工作台 Agent 选择。
- **管理端与组件库**：`@plugento/ui`（Ant Design 6 / Ant Design X 2 / ProComponents 3）、简约白蓝企业主题、`PagedTable` 统一分页（10/20/50、总数、跳页）、分组导航 4 组 9 页。
- **操作审计**：`@AuditAction` + 拦截器统一记录写操作、认证事件（登录/失败/刷新/刷新失败/登出）、脱敏请求参数与 before/after 变更差异、操作日志详情抽屉。
- **Agent 运行追踪**：独立 `trace_runs/trace_spans/trace_events` 表与 `TraceJdbc` 连接池；热路径入队、Redis Streams 消费组、批量写入、内存队列回退；7/30/90 天分级保留；确定性 Head 采样（默认 0.2，错误/摘要/关键事件必留）；OTLP/HTTP JSON 与 Protobuf、gRPC 4317、API Key 鉴权；运行详情抽屉三 Tabs（瀑布图/事件/审计）与审计互链。
- **SDK 与集成**：Java 扩展 SDK、Python/TypeScript/Java 插件 SDK、渠道 SDK、插件 UI 协议与 `@plugento/plugin-ui` 宿主、ACP 外部 Harness 适配说明。
- **工程与文档**：GitHub Actions CI（后端 MySQL 8 集成测试、前端构建、多语言 SDK 检查）；`scripts/test-db.sh` 测试库脚本；`spec/` 元仓库第一版（产品/架构/数据/API/前端/扩展/审计追踪/安全/测试、9 份 ADR、实现日志、4 张 SVG 图）。

### Changed
- 界面主题从早期玻璃拟态尝试切换为简约白蓝企业风（玻璃主题已弃用）。
- 扩展配置保存后通过 `ToolRegistry.resetProvider` 懒重建插件连接，使新配置生效。
- Run 步骤明细改由追踪管线写入，管理端步骤查询优先读取 Trace 并兼容旧 `run_steps`。

### Fixed
- 修复同秒刷新签发的 JWT access token 相同导致 CI 测试失败：签发时加入随机 `jti`。

### Security
- 模型 API Key 与扩展 secret 使用 AES-256-GCM 加密存储且接口不回显。
- 审计请求参数与变更差异递归脱敏并截断；图标上传校验大小与 magic；zip 安装防路径逃逸；OTLP 支持 API Key 鉴权；`/v1/traces` 经反向代理对外暴露。
