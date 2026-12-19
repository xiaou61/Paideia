# Plugento 元仓库 · Spec Source of Truth

> 状态：Active · 版本：`0.0.1-rc.1` · 最后更新：2026-12-19
> 定位：本目录是 Plugento 的**设计、需求、契约与实现过程元仓库（meta-repo）**。代码回答「现在怎么运行」，`spec/` 回答「为什么这样设计、契约是什么、哪些决策已经拍板、以后改需求要同步哪里」。

## 1. 仓库关系

| 位置 | 角色 | 维护方式 |
| --- | --- | --- |
| **`spec/`（本目录）** | 规范与设计真源（元仓库） | **每个需求 / 修复 / 架构调整必须同步更新** |
| `.agent/notes/` | 早期构思、调研与工作笔记 | 保留历史，不作为最终契约；重要结论沉淀进 `spec/` |
| `.agent/topics/` | 专题深挖（如 Agent 运行追踪调研与决策） | 专题沉淀后同步摘要到 `spec/` |
| `docs/` | 面向插件开发者的使用指南 | 使用方式变化时更新 |
| `README.md` | 项目入口、快速开始、能力列表 | 对外能力/启动方式变化时更新 |
| 代码（backend / frontend / sdk / plugins） | 行为事实源 | 以已推送代码为准；与 spec 冲突时反推补齐 spec 或先改 spec 再改代码 |

## 2. 文档导航

| 文档 | 内容 |
| --- | --- |
| [00-product-overview.md](00-product-overview.md) | 产品定位、目标用户、rc.1 范围、角色、版本策略、核心原则 |
| [01-architecture.md](01-architecture.md) | 总体架构图、11 个后端模块与依赖规则、14 个槽位、前端 workspace、部署拓扑 |
| [02-domain-data-model.md](02-domain-data-model.md) | 23 张表、实体关系、Run/扩展/刷新令牌状态机、保留与迁移规则 |
| [03-api-spec.md](03-api-spec.md) | REST / SSE / OTLP 接口清单、统一分页、鉴权、错误格式、审计动作 |
| [04-frontend-ux.md](04-frontend-ux.md) | 白蓝简约企业设计系统、`@plugento/ui`、管理端 9 个页面、工作台交互 |
| [05-agents-skills-marketplace.md](05-agents-skills-marketplace.md) | 多 Agent、Agent 市场、技能市场、技能组合与会话绑定 |
| [06-extensions-slots-sdk.md](06-extensions-slots-sdk.md) | 插件清单、配置注入、zip 生命周期、槽位绑定、多语言 SDK |
| [07-audit-and-tracing.md](07-audit-and-tracing.md) | 管理员操作审计、请求/变更脱敏、Agent 运行追踪、采样、OTLP |
| [08-security-and-config.md](08-security-and-config.md) | 认证授权、JWT/Refresh、SecretBox、上传校验、环境变量清单 |
| [09-testing-and-delivery.md](09-testing-and-delivery.md) | 测试矩阵、GitHub Actions、构建/部署/发布流程 |
| [glossary.md](glossary.md) | 术语表 |
| [adr/README.md](adr/README.md) | 架构决策记录（ADR）索引 |
| [process/implementation-log.md](process/implementation-log.md) | 实现过程时间线、提交与验证记录 |
| [process/feature-change-checklist.md](process/feature-change-checklist.md) | 每次需求变更的 spec 同步 checklist |
| [process/feature-spec-template.md](process/feature-spec-template.md) | 新需求/特性规格模板 |
| [diagrams/](diagrams/) | 自包含图集（架构图、业务架构图、运行追踪架构/业务流程图） |

## 3. 强制维护规则（所有后续需求必须遵守）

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
3. **有取舍就写 ADR**：涉及架构、数据模型、技术选型、协议、UI 方向、保留/采样策略等拍板结论时，在 `adr/` 新增一份 ADR（编号递增），并更新 `adr/README.md`；推翻旧决策时新 ADR 标记 `Supersedes`，不删除旧记录。
4. **实现过程必须留痕**：完成一个需求后，在 `process/implementation-log.md` 补充：日期、需求摘要、关键改动、验证方式、关联提交；新需求开始前可复制 `process/feature-spec-template.md` 写下目标/非目标/验收。
5. **图随架构更新**：架构、数据流、运行追踪流程变化时同步更新 `diagrams/` 下对应 SVG（或注明由哪份文档替代）。
6. **公开仓库脱敏**：`spec/` 与所有被 Git 跟踪的文件一律不得写入真实服务器地址、账号、口令、Token、API Key、数据库连接串、私钥；只允许写环境变量名与占位符。敏感值只放服务器本机或本地被忽略文件。
7. **事实源优先级**：已推送代码 > 本 spec > `.agent/` 旧笔记；发现代码已上线但 spec 落后，先按代码反推补齐 spec；若需求先行，则先改 spec/ADR，再实现代码。
8. **版本同步**：`MANIFEST.yaml`、`README.md` 与本目录文档头保持同一版本口径（当前 `0.0.1-rc.1`，后续 `0.0.1-rc.N`）。

## 4. 推荐工作流（每次新需求）

1. 在 `spec/process/feature-spec-template.md` 复制一份需求说明（或直接在对应域文档追加章节），写清背景、目标/非目标、接口/数据/权限/审计/追踪/UI、验收标准与本轮需更新的文档清单。
2. 有重大取舍 → 新增 ADR。
3. 实现代码 + 自动化测试（后端集成测试 / 前端构建 / SDK 测试）。
4. 按 `process/feature-change-checklist.md` 逐项核对，补齐文档与图。
5. 在 `process/implementation-log.md` 追加记录与提交号。
6. 验证、部署、提交并推送；不自行发版。
