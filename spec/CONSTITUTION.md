# Plugento 工程宪章（Constitution）

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19

本宪章是 Plugento 的**不可轻易妥协的工程原则**（参考 GitHub Spec Kit 的 Constitution 实践）。所有规格、计划、代码、测试与评审都必须满足以下条款；偏离必须在 ADR 或特性规格中明确记录理由。

## 第一条 · 规格是真源

`spec/` 元仓库是设计、契约与决策的唯一权威入口。代码回答“现在怎么运行”，`spec/` 回答“为什么这样设计、契约是什么、改需求同步哪里”。任何需求、修复、重构必须在同一提交中同步更新对应规格、ADR（如涉及取舍）与实现日志；发现代码与规格不一致时以已推送代码为准立即补齐规格。严禁“只改代码不更新规格”。

## 第二条 · 微内核与槽位边界

内核（`plugento-kernel`）只依赖 `kernel-api` 与 `common`，不得依赖任何 `builtin-*` 模块。所有可变能力必须通过 14 个槽位契约与 `SlotRegistry` 接入；内置实现和第三方插件走同一路径。跨模块只能访问对方 `.api.` 包。`ModularityTest` 是构建期硬门禁。

## 第三条 · 简单优先、反过度抽象

选择能完整解决问题的最小方案：先复用现有工具、组件、槽位与模式，再考虑新增抽象；不为“以后可能需要”预埋选项或配置；不引入只为几行逻辑的新依赖。新增抽象必须有第二个真实使用场景，否则写进 Roadmap 而不是现在实现。

## 第四条 · 集成优先的可验证性

优先用真实依赖验证：真实 MySQL、真实插件子进程、真实 HTTP/SSE/OTLP 与 gRPC；纯逻辑才写单元测试。每个新能力至少有一个可重复的自动化验证（集成测试/守卫测试/构建检查/SDK 测试），并提供清晰的验收标准。新迁移必须符合 14 位时间戳规则并通过 `MigrationVersionFormatTest`。

## 第五条 · 契约统一、向后兼容

列表接口统一 `PageQuery` / `PageResult`，前端统一 `PagedTable` 或统一分页器；错误响应统一 `{ "error": "…" }`。写接口必须带 `@AuditAction` 与中文描述。接口路径位于 `/api/v1/` 下；破坏性变更需要显式 ADR 与迁移/兼容方案；Flyway 迁移只增不改。

## 第六条 · 公共仓库零敏感信息

Plugento 是公开仓库。被 Git 跟踪的任何文件（源码、配置、文档、`spec/`、`.agent/`、提交信息、Issue/PR、截图）都不得包含真实服务器地址/端口、账号、口令、Token、API Key、私钥或数据库/Redis 连接串。只允许写环境变量名与占位符；真实值只放服务器本机或被忽略的本地文件。`scripts/spec-check.py` 的敏感扫描必须通过。

## 第七条 · 安全边界内置

密码 BCrypt 存储；JWT 含随机 `jti`，refresh token 只存哈希并轮换、重用即吊销整条 family；敏感配置与模型 Key 用 `SecretBox`（AES-256-GCM）加密且不回显；审计与日志递归脱敏；上传/图标/zip 校验大小、magic 与路径逃逸；第三方插件默认 `community` 信任等级，所有工具需人工确认；生产 OTLP 必须配置 API Key。

## 第八条 · 审计与追踪分离

操作审计（`audit_logs`）强一致、不采样、长期保留，记录谁在何时做了什么与变更差异；运行追踪（`trace_*`）热路径只入队不阻塞业务，异步批量落库，按 7/30/90 天分级保留并采样，但 Run 摘要、关键事件与非成功 span 必须保留。两者通过 `run_id` / `runId` 关联，不得合并成一条管线。

## 第九条 · UI 体系与组件库治理

业务应用只从 `@plugento/ui` 导入组件（底层 Ant Design 6 / Ant Design X 2 / ProComponents 3），颜色、圆角、阴影集中在主题 token 与 `base.css`。视觉方向为简约白蓝企业风（玻璃拟态已否决）。新组件先查开源库是否已有，再考虑在 `@plugento/ui` 二次封装；保证中文优先与基本可访问性。

## 第十条 · 可运维、可演进、诚实记录限制

环境配置只通过环境变量与忽略文件注入，`.env.example` 只有占位符；新环境变量同步 `application.yml`、`08-security-and-config.md` 与 `.env.example`。每条已知限制、技术债与未验证项必须诚实记录在质量属性文档、Roadmap 或实现日志中，不把“未验证”写成“已完成”。部署只到运维指定的当前服务器，不自行发版、不打 tag、不 force push。

## 第十一条 · 决策与过程留痕

有取舍就写 ADR（`spec/adr/ADR-XXXX-*.md`，模板见 `spec/adr/_template.md`）；每个迭代/需求追加到 `spec/process/implementation-log.md`；对外可见变化按 Keep a Changelog 记入根 `CHANGELOG.md`；术语变化同步 `glossary.md`；架构/数据流变化同步 `diagrams/`。文档本身是代码：链接、锚点、清单、版本与敏感扫描由 `python scripts/spec-check.py` 在 CI 中自动校验。

## 第十二条 · 修订程序

宪章条款的修改必须通过一份新 ADR：说明动机、影响范围、迁移方式与确认结果，并由维护者确认。修改后同步更新本文件头部版本/日期、`spec/MANIFEST.yaml` 与相关规格；不得静默修改宪章。宪章正文与 ADR 冲突时以较新的 ADR 为准，并回写修订宪章或记录例外。
