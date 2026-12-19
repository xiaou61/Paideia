# Plugento 元仓库 · Spec Source of Truth

> 状态：Active · 版本：`0.0.1-rc.1` · 最后更新：2026-12-19
> 定位：本目录是 Plugento 的**设计、需求、契约、决策与实现过程元仓库（meta-repo）**。代码回答「现在怎么运行」，`spec/` 回答「为什么这样设计、契约是什么、哪些决策已经拍板、以后改需求要同步哪里」。

## 1. 仓库关系（事实源优先级）

| 位置 | 角色 | 维护方式 |
| --- | --- | --- |
| **`spec/`（本目录）** | 规范与设计真源（元仓库） | **每个需求 / 修复 / 架构调整必须同步更新** |
| `scripts/spec-check.py` + CI `docs` job | 文档自动化门禁（清单、链接、锚点、ADR、版本、敏感扫描） | 每次推送/PR 自动执行 |
| `CHANGELOG.md`（根目录） | 面向使用者的版本变更记录（Keep a Changelog） | 对外可见变更时更新 |
| `.agent/notes/` | 早期构思、调研与工作笔记 | 保留历史，不作为最终契约；重要结论沉淀进 `spec/` |
| `.agent/topics/` | 专题深挖（如 Agent 运行追踪调研与决策） | 专题沉淀后同步摘要到 `spec/` |
| `docs/` | 面向插件开发者的操作指南（how-to） | 使用方式变化时更新 |
| `README.md`（根目录） | 项目入口、快速开始、能力列表 | 对外能力/启动方式变化时更新 |
| 代码（backend / frontend / sdk / plugins）+ 迁移 + 测试 | 行为事实源 | 以已推送代码为准；与 spec 冲突时立即补齐 spec 或先改 spec 再改代码 |

**事实源优先级：已推送代码/迁移/测试 > `spec/` > `.agent/` 旧笔记 > 提交历史。**

文档类型分工（参考 Diátaxis）：`spec/` = 参考（reference）+ 解释（explanation，为什么/契约/决策）；`docs/` = 操作指南（how-to）；`README.md` = 入口与概览；`CHANGELOG.md` = 变更记录；`.agent/` = 过程草稿与调研原始记录。

## 2. 文档导航

| 文档 | 内容 |
| --- | --- |
| [CONSTITUTION.md](CONSTITUTION.md) | **工程宪章**：12 条不可轻易妥协的原则（规格真源、微内核边界、简单优先、集成测试、契约统一、公开仓库红线、安全、审计与追踪分离、UI 治理、诚实记录、决策留痕、修订程序） |
| [00-product-overview.md](00-product-overview.md) | 产品定位、目标用户、rc.1 范围、系统上下文与约束、成功度量、版本策略 |
| [01-architecture.md](01-architecture.md) | 总体架构图、11 个后端模块与依赖规则、14 个槽位、运行时链路、前端 workspace、部署拓扑、arc42 对照 |
| [02-domain-data-model.md](02-domain-data-model.md) | 23 张表、实体关系、Run/扩展/刷新令牌状态机、保留与迁移规则 |
| [03-api-spec.md](03-api-spec.md) | REST / SSE / OTLP 接口清单、统一分页、鉴权、错误格式、审计动作 |
| [04-frontend-ux.md](04-frontend-ux.md) | 白蓝简约企业设计系统、`@plugento/ui`、管理端 9 个页面、工作台交互 |
| [05-agents-skills-marketplace.md](05-agents-skills-marketplace.md) | 多 Agent、Agent 市场、技能市场、技能组合与会话绑定 |
| [06-extensions-slots-sdk.md](06-extensions-slots-sdk.md) | 插件清单、配置注入、zip 生命周期、槽位绑定、多语言 SDK |
| [07-audit-and-tracing.md](07-audit-and-tracing.md) | 管理员操作审计、请求/变更脱敏、Agent 运行追踪、采样、OTLP |
| [08-security-and-config.md](08-security-and-config.md) | 认证授权、JWT/Refresh、SecretBox、上传校验、环境变量清单 |
| [09-testing-and-delivery.md](09-testing-and-delivery.md) | 测试矩阵、GitHub Actions（含 docs job）、构建/部署/发布流程 |
| [10-quality-attributes.md](10-quality-attributes.md) | 质量目标、质量场景、非功能需求、外部约束、风险与技术债台账（TD-01…）、复核节奏 |
| [11-requirements-traceability.md](11-requirements-traceability.md) | 需求编号 `REQ-<域>-<NN>`、rc.1 追溯矩阵（需求→规格→实现→测试→ADR）、计划/延后需求、测试覆盖反查 |
| [ROADMAP.md](ROADMAP.md) | 版本路线图（rc.1 完成 / rc.2、rc.3 候选 / 0.0.1 毕业标准 / 未来探索 / 明确不做） |
| [REFERENCES.md](REFERENCES.md) | 业界实践调研来源（Spec Kit、MADR、KEP、Rust RFC、arc42、Keep a Changelog、Diátaxis、docs-as-code CI）、借鉴落点与刻意不照搬项 |
| [glossary.md](glossary.md) | 术语表（ubiquitous language） |
| [adr/README.md](adr/README.md) | 架构决策记录（ADR）索引、状态生命周期与模板说明；模板文件 [adr/_template.md](adr/_template.md) |
| [process/implementation-log.md](process/implementation-log.md) | 实现过程时间线、提交、验证记录与已知缺口 |
| [process/feature-change-checklist.md](process/feature-change-checklist.md) | 每次需求变更的 spec 同步、工程配套、验证、脱敏核对清单 |
| [process/feature-spec-template.md](process/feature-spec-template.md) | 新需求/特性规格模板（状态生命周期、需求编号、用户故事、风险、推行/回滚、毕业标准、未决问题、先例） |
| [diagrams/](diagrams/) | 自包含图集（整体架构、业务架构、运行追踪架构/业务流程，4 张 SVG） |
| [MANIFEST.yaml](MANIFEST.yaml) | 元仓库清单：版本、日期、文档/流程/ADR/图/校验脚本/变更日志登记 |

根目录相关：[CHANGELOG.md](../CHANGELOG.md)、[AGENTS.md](../AGENTS.md)、[README.md](../README.md)、[.env.example](../.env.example)、[scripts/spec-check.py](../scripts/spec-check.py)。

## 3. 业界“源仓库”要素对照

> 调研来源与链接见 [REFERENCES.md](REFERENCES.md)。传统开源项目的“规格/源仓库”通常不是只有一份 README，而是由以下要素组成；Plugento 逐项落地如下。

| 业界要素 | 代表实践 | Plugento 落点 |
| --- | --- | --- |
| 项目宪章 / 不可妥协原则 | Spec Kit `constitution.md` | [CONSTITUTION.md](CONSTITUTION.md) |
| 系统规格与架构说明 | arc42 12 节、C4/部署图 | [00](00-product-overview.md)–[09](09-testing-and-delivery.md)、`diagrams/`、[glossary.md](glossary.md) |
| 架构决策记录（ADR） | MADR / ADR 社区 | [adr/](adr/README.md)（0001–0010 + `_template.md`） |
| 需求→实现→测试可追溯 | Spec Kit traceability、KEP | [11-requirements-traceability.md](11-requirements-traceability.md) |
| 质量属性、约束、风险与技术债 | arc42 §10/§11、KEP PRR | [10-quality-attributes.md](10-quality-attributes.md) |
| 特性提案 / 变更规格模板 | RFC / KEP / Spec Kit feature spec | [process/feature-spec-template.md](process/feature-spec-template.md) |
| 路线图与毕业标准 | KEP Graduation Criteria | [ROADMAP.md](ROADMAP.md) |
| 变更日志 | Keep a Changelog | 根 [CHANGELOG.md](../CHANGELOG.md) |
| 实现过程记录 | Implementation History | [process/implementation-log.md](process/implementation-log.md) |
| 先例与参考资料 | Prior art / References | [REFERENCES.md](REFERENCES.md) |
| 文档自动化校验 | docs-as-code CI | [scripts/spec-check.py](../scripts/spec-check.py) + CI `docs` job |

## 4. 强制维护规则（所有后续需求必须遵守）

1. **代码与 spec 同一提交更新**：任何新需求、缺陷修复、接口/表/配置/页面调整，必须在同一个 PR/提交中更新对应 `spec/` 文档；不允许只有代码没有 spec。
2. **按变更面映射文档**：
   - 模块划分、依赖规则、槽位能力、部署拓扑 → `01-architecture.md`
   - 表结构 / 迁移 / 状态机 / 保留策略 → `02-domain-data-model.md`
   - Controller / API / DTO / 分页 / 鉴权 / 错误码 → `03-api-spec.md`
   - 前端页面 / 主题 token / 组件库 / 交互 → `04-frontend-ux.md`
   - Agent / 技能 / 市场 / 会话绑定 → `05-agents-skills-marketplace.md`
   - 插件 manifest / 生命周期 / 槽位 / SDK → `06-extensions-slots-sdk.md`
   - 审计事件 / 字段脱敏 / 运行追踪 / 采样 / OTLP → `07-audit-and-tracing.md`
   - 认证安全 / 密钥 / 上传校验 / 环境变量 → `08-security-and-config.md`
   - 测试 / CI / 构建 / 部署 / 发布流程 → `09-testing-and-delivery.md`
   - 质量目标 / NFR / 风险与技术债 → `10-quality-attributes.md`
   - 需求新增/状态/验证方式变化 → `11-requirements-traceability.md`
   - 版本范围 / 候选 / 毕业标准 → `ROADMAP.md`
   - 工程原则/宪章 → `CONSTITUTION.md`（须经新 ADR 修订）
   - 对外可见功能变化 → 根 `CHANGELOG.md`
3. **有取舍就写 ADR**：涉及架构、数据模型、技术选型、协议、UI 方向、保留/采样策略等拍板结论时，参考 [adr/_template.md](adr/_template.md) 在 `adr/` 新增 `ADR-XXXX-*.md`（状态/日期/决策者、背景与问题、备选方案、决策、后果、确认方式、参考），并更新 `adr/README.md`；推翻旧决策时新 ADR 标记 `Supersedes`，不删除旧记录。
4. **实现过程必须留痕**：完成一个需求后，在 `process/implementation-log.md` 追加：日期、需求摘要、关键改动、验证方式、关联提交；新需求开始前复制 `process/feature-spec-template.md` 写下背景、状态、需求编号、目标/非目标、验收标准、风险与回滚。
5. **图随架构更新**：架构、数据流、运行追踪流程变化时同步更新 `diagrams/` 下对应 SVG 并登记到 `MANIFEST.yaml`。
6. **公开仓库脱敏**：`spec/` 与所有被 Git 跟踪的文件一律不得写入真实服务器地址、账号、口令、Token、API Key、数据库连接串、私钥；只允许写环境变量名与占位符。敏感值只放服务器本机或本地被忽略文件。`spec-check.py` 会做基础扫描。
7. **需求可追溯**：新增能力分配 `REQ-<域>-<NN>` 并在 `11-requirements-traceability.md` 登记；完成的 REQ 必须能指到规格、实现锚点与验证方式。
8. **版本同步**：`MANIFEST.yaml`、`spec/README.md`、各规格文档头与根 `README.md` 保持同一版本口径（当前 `0.0.1-rc.1`，后续 `0.0.1-rc.N`）。
9. **原则合规**：所有变更不得违反 [CONSTITUTION.md](CONSTITUTION.md)；偏离需在 ADR 或特性规格中明确记录理由。
10. **自动化校验**：提交前运行 `python scripts/spec-check.py`；推送后确认 CI 三个 job（`backend`、`frontend`、`docs`）为绿色（由维护者/会话后续跟进，不自行发版）。

## 5. 推荐工作流（每次新需求）

1. 读 [CONSTITUTION.md](CONSTITUTION.md)、本 README 与相关域文档；复制 [feature-spec-template.md](process/feature-spec-template.md) 写清背景、目标/非目标、需求编号、接口/数据/权限/审计/追踪/UI、风险与回滚、验收标准、待更新文档清单。
2. 有重大取舍 → 按 [adr/_template.md](adr/_template.md) 新增 ADR。
3. 实现代码 + 自动化测试（后端集成测试 / 前端构建 / SDK 测试）。
4. 按 [feature-change-checklist.md](process/feature-change-checklist.md) 逐项核对，补齐规格、`11-requirements-traceability.md`、`10-quality-attributes.md`（如涉及质量/风险）、根 `CHANGELOG.md` 与图。
5. 在 `implementation-log.md` 追加记录；运行 `python scripts/spec-check.py` 直至通过。
6. 验证、部署、提交并推送；不自行发版；确认 CI 结果。

## 6. 本地校验命令

```bash
# 仅校验元仓库与文档（零依赖）
python scripts/spec-check.py
```

校验项：MANIFEST 清单与 README 导航覆盖、ADR 编号连续与索引/格式、本地链接与标题锚点、标题层级、文档头部与版本口径、敏感信息扫描、CI 接入检查。校验范围：`spec/**/*.md`、`AGENTS.md`、`README.md`、`CHANGELOG.md`、`.env.example`。
