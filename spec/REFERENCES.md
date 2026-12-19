# 参考资料与业界实践来源（References & Prior Art）

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19
> 调研日期：2026-12-19。外部链接与规范会演进，引用时以官方最新版本为准；本文记录**我们借鉴了什么、落在哪里、哪些刻意没照搬**。

## 1. 元仓库/规格实践来源

| 来源 | 类型 | 链接 | 核心做法 | Plugento 落点 |
| --- | --- | --- | --- | --- |
| GitHub Spec Kit · Spec-Driven Development | 规范驱动开发工具与方法论 | <https://github.com/github/spec-kit> · <https://github.com/github/spec-kit/blob/main/spec-driven.md> | 规格作为首要工件；项目 `constitution`（不可轻易妥协的原则）；`spec → plan → tasks → implement → converge`；需求必须可测试、用 `[NEEDS CLARIFICATION]` 标出歧义；模板内置检查清单与宪法合规门禁；每个技术决策可追溯到需求；避免推测性功能与过度抽象 | [CONSTITUTION.md](CONSTITUTION.md)、[process/feature-spec-template.md](process/feature-spec-template.md)、[11-requirements-traceability.md](11-requirements-traceability.md) |
| MADR · Markdown Architectural Decision Records | ADR 模板规范 | <https://adr.github.io/madr/> · <https://github.com/adr/madr> | 单决策一文件；`NNNN-title-with-dashes.md`；状态/日期/决策者；Context and Problem Statement、Decision Drivers、Considered Options、Decision Outcome、Consequences（Good/Bad）、Confirmation、Pros/Cons、More Information；用 markdownlint 校验 | [adr/README.md](adr/README.md)、[adr/_template.md](adr/_template.md)、`adr/ADR-0001..0010` |
| Architecture Decision Record 社区 | ADR 概念与索引 | <https://github.com/architecture-decision-record/architecture-decision-record> | 记录重要架构决策及其上下文与后果；编号与状态生命周期（proposed/accepted/deprecated/superseded） | `adr/` 索引与状态字段；ADR-0003 记录被取代的玻璃主题 |
| Kubernetes KEP 模板 | 增强提案（Enhancement Proposal） | <https://github.com/kubernetes/enhancements/tree/master/keps/NNNN-kep-template> | 元数据 YAML（标题、作者、状态、评审/批准人、replaces、see-also、stage、milestones）；Summary / Motivation / Goals / Non-Goals / Proposal / User Stories / Risks & Mitigations / Design Details / Test Plan / Graduation Criteria / Upgrade-Downgrade / Production Readiness（回滚、监控、SLO/SLI、依赖、可伸缩、故障排查）/ Implementation History / Drawbacks / Alternatives | 特性规格模板加入状态、目标/非目标、干系人、风险与缓解、测试计划、毕业标准、未决问题、推行/回滚与实现历史；[ROADMAP.md](ROADMAP.md) 毕业标准 |
| Rust RFC 模板 | RFC 模板 | <https://github.com/rust-lang/rfcs/blob/master/0000-template.md> | 元数据头（Feature Name/Start Date/RFC PR/Issue）；Summary / Motivation / Guide-level explanation / Reference-level explanation / Drawbacks / Rationale and alternatives / Prior art / Unresolved questions / Future possibilities | 特性规格模板的“参考实现/指南级说明/备选方案/先例/未决问题/未来可能性”章节；本文即 prior art 记录 |
| arc42 | 架构文档模板（12 节） | <https://arc42.org/overview> | 1 引言与目标、2 约束、3 上下文与范围、4 解决方案策略、5 构建块视图、6 运行时视图、7 部署视图、8 横切概念、9 架构决策、10 质量需求、11 风险与技术债、12 术语表 | 01（构建块/运行时/部署）、02（数据）、07（横切）、08（约束/安全）、10（质量属性/约束/风险与技术债）、adr、glossary；对照见 [README.md](README.md) |
| Keep a Changelog 1.1.0 | 变更日志规范 | <https://keepachangelog.com/en/1.1.0/> | 面向人而非 git log；每个版本都有记录；`Unreleased` + 版本分组；Added / Changed / Deprecated / Removed / Fixed / Security；日期用 ISO `YYYY-MM-DD`；说明是否遵循语义化版本 | 根 [CHANGELOG.md](../CHANGELOG.md)（`0.0.1-rc.N` 预发布口径） |
| Diátaxis | 技术文档分类框架 | <https://diataxis.fr/> | 四类文档：教程（tutorials）、操作指南（how-to guides）、参考（reference）、解释（explanation），按用户需求组织而非按作者方便 | `spec/` = 参考 + 解释（为什么/契约/决策）；`docs/` = 操作指南（插件开发指南）；`README.md` / `CHANGELOG.md` = 入门与变更 |
| Docs-as-code CI（DocFit 指南） | 文档工程化检查 | <https://docfit.dev/blog/docs-as-code-ci> | PR 上跑构建/结构/lint/链接/API 规范检查；内部链接每次 PR、外部链接定期；CI 只能验证“格式对不对”，不能验证“内容是否仍然真实”，需要流程保证 | [scripts/spec-check.py](../scripts/spec-check.py)（清单/链接/锚点/标题层级/ADR/版本/敏感扫描）+ CI `docs` job；人工同步清单负责“真实性” |

## 2. 开放协议与外部技术参考

| 参考 | 链接 | 在 Plugento 中的使用 |
| --- | --- | --- |
| Model Context Protocol（MCP） | <https://modelcontextprotocol.io/> | 工具插件协议：stdio（默认）与预留 Streamable HTTP；`tools/list`、`tools/call`、annotations 与信任等级 |
| Agent Client Protocol（ACP） | <https://agentclientprotocol.com/> | 外部 Harness 适配（`harness-acp`，通过 `PLUGENTO_ACP_COMMAND` 启用） |
| OpenTelemetry Protocol（OTLP） | <https://opentelemetry.io/docs/specs/otlp/> | `POST /v1/traces`（JSON/Protobuf）与 gRPC `TraceService.export` |
| OpenTelemetry GenAI 语义约定 | <https://opentelemetry.io/docs/specs/semconv/gen-ai/> | `gen_ai.tool.name`、`gen_ai.request.model`、`gen_ai.usage.*` 等属性映射 |
| OpenTelemetry / Langfuse / Arize Phoenix / Opik 等追踪架构思想 | 见 `.agent/topics/agent-run-tracing.md` 调研表 | 热路径入队、批量落库、状态与 Trace 拆分、分级保留、摘要/引用、OTLP 兼容；不内嵌第三方全栈 |

## 3. 业界“源仓库/规格仓库”要素对照

| 常见要素 | 传统做法 | Plugento 落地 | 状态 |
| --- | --- | --- | --- |
| 项目宪章 / 原则 | Spec Kit `constitution.md` | [CONSTITUTION.md](CONSTITUTION.md) | 新增 |
| 系统规格与架构 | arc42 / 分章文档 | `00`–`09` | 已有 |
| 决策记录 | MADR / `docs/adr` | `adr/` + `_template.md` + 索引 | 优化 |
| 需求可追溯 | Spec Kit / KEP 要求决策追溯到需求 | [11-requirements-traceability.md](11-requirements-traceability.md) | 新增 |
| 质量属性 / SLO / 技术债 | arc42 §10/§11、KEP PRR | [10-quality-attributes.md](10-quality-attributes.md) | 新增 |
| 特性提案 / 变更规格 | RFC / KEP / Spec Kit feature spec | [process/feature-spec-template.md](process/feature-spec-template.md)（升级） | 优化 |
| 路线图 / 毕业标准 | KEP Graduation Criteria | [ROADMAP.md](ROADMAP.md) | 新增 |
| 变更日志 | Keep a Changelog | 根 [CHANGELOG.md](../CHANGELOG.md) | 新增 |
| 术语表 / 图示 | arc42 §12、C4/arc42 图 | `glossary.md`、`diagrams/` | 已有 |
| 过程记录 | Implementation History | [process/implementation-log.md](process/implementation-log.md) + 清单 | 已有（升级） |
| 参考资料 | Prior art / References | 本文件 | 新增 |
| 文档自动化校验 | docs-as-code CI（lint/链接/锚点） | `scripts/spec-check.py` + CI `docs` job | 新增 |
| 版本化发布说明 | SemVer + CHANGELOG | `0.0.1-rc.N` + CHANGELOG；不自行发版 | 已有/新增 |

## 4. 刻意没有照搬的部分

- **不引入完整的 Spec Kit CLI / 分阶段命令体系**：团队/个人规模用 `spec/` 目录 + 模板 + 检查脚本已足够，避免额外工具链依赖。
- **不为每个小改动建 `specs/NNN-slug/` 独立目录**：沿用现有 `00`–`09` 按域整理 + `implementation-log` 记录过程；需要完整提案时使用特性规格模板并在必要时上升为 ADR。
- **不引入 Vale / markdownlint / lychee 等外部依赖作为硬门禁**：CI 只依赖 Python 标准库的 `spec-check.py`（离线、零依赖、Windows/Linux 一致）；外部链接每周巡检对公开仓库收益有限，暂不做自动外链检查。
- **不照搬完整的 Kubernetes PRR 问卷**：按 Plugento 规模压缩为质量场景、NFR 与风险台账（TD-01…）以及特性模板中的推行/回滚/可观测问题。
- **不把 CDN/文档站点框架纳入仓库**：Markdown 直接可读，避免维护第二套发布流水线。
