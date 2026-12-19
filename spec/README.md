# Plugento 元仓库 · Spec Source of Truth

> 状态：Active · 版本：`0.0.1-rc.1` · 最后更新：2026-12-19
> 定位：`spec/` 是 Plugento 的**设计与规范真源**，按文件夹分域整理。代码回答「现在怎么运行」，`spec/` 回答「为什么这样设计、契约是什么、哪些决策已经拍板、以后改需求要同步哪里」。

## 1. 目录结构

```text
spec/
├── README.md                         本文件：导航与维护约定
├── product/
│   ├── overview.md                   产品定位、角色、rc.1 范围、核心原则、版本策略
│   └── product/glossary.md                   术语表
├── architecture/
│   ├── overview.md                   总体架构、11 个模块、14 个槽位、运行时链路、前端结构、部署拓扑
│   ├── data-model.md                 23 张表、实体关系、状态机、保留与迁移规则
│   └── diagrams/                     架构图与业务流程图（4 张 SVG）
├── api/
│   └── api.md                        REST / SSE / OTLP 接口、统一分页、鉴权、错误格式、审计动作
├── frontend/
│   └── ux.md                         白蓝设计系统、组件库、工作台与管理端交互
├── agents/
│   └── agents-and-skills.md          多 Agent、Agent 市场、技能市场与技能组合
├── extensions/
│   └── extensions-and-slots.md       插件清单、配置注入、zip 生命周期、槽位绑定、多语言 SDK
├── operations/
│   ├── audit-and-tracing.md          操作审计、运行追踪、采样、OTLP、Trace UI
│   ├── security-and-config.md        认证授权、加密脱敏、上传校验、环境变量
│   └── testing-and-delivery.md       测试矩阵、CI、构建、部署与发布
└── adr/
    ├── README.md                     ADR 索引与模板
    └── ADR-0001 … ADR-0009           架构决策记录
```

## 2. 文档导航

| 目录 | 文档 | 内容 |
| --- | --- | --- |
| `product/` | [overview.md](product/overview.md) | 产品定位、目标用户与角色、rc.1 范围、明确不做、核心原则、版本策略 |
| `product/` | [product/glossary.md](product/glossary.md) | 术语表（ubiquitous language） |
| `architecture/` | [overview.md](architecture/overview.md) | 总体/业务架构图、模块依赖规则、14 槽位、核心运行时链路、前端包结构、部署拓扑 |
| `architecture/` | [data-model.md](architecture/data-model.md) | 数据表、实体关系、Run/扩展/Refresh Token 状态机、保留与迁移规则 |
| `architecture/` | [diagrams/](architecture/diagrams/) | 自包含 SVG 图集（整体架构、业务架构、追踪技术架构、追踪业务流程） |
| `api/` | [api.md](api/api.md) | 认证、工作台、管理端、OTLP 接口清单与统一分页/鉴权/错误约定 |
| `frontend/` | [ux.md](frontend/ux.md) | 简约白蓝企业风、`@plugento/ui` 令牌与组件、工作台三栏、管理端 4 组 9 页 |
| `agents/` | [agents-and-skills.md](agents/agents-and-skills.md) | AgentProfile 模型、5 个 Agent 模板、技能来源与模板、技能组合逻辑、图标上传 |
| `extensions/` | [extensions-and-slots.md](extensions/extensions-and-slots.md) | 插件 manifest、信任等级、配置加密与注入、安装/回滚、槽位、SDK |
| `operations/` | [audit-and-tracing.md](operations/audit-and-tracing.md) | 管理员审计链路与脱敏、运行追踪管线、采样、OTLP、Trace UI 与已知限制 |
| `operations/` | [security-and-config.md](operations/security-and-config.md) | 公开仓库红线、认证授权、SecretBox、边界防护、环境变量清单 |
| `operations/` | [testing-and-delivery.md](operations/testing-and-delivery.md) | 测试分层、本地测试命令、GitHub Actions、交付 runbook、质量门禁 |
| `adr/` | [adr/README.md](adr/README.md) | ADR 索引、命名约定与模板；9 份已采纳决策 |

其他入口：[AGENTS.md](../AGENTS.md)（协作规则）、[README.md](../README.md)（项目入口）、[docs/plugin-development.md](../docs/plugin-development.md)（插件开发指南）、[`.agent/notes`](../.agent/notes/) 与 [`.agent/topics`](../.agent/topics/)（过程笔记与专题调研）。

## 3. 仓库关系与事实源优先级

| 位置 | 角色 |
| --- | --- |
| `spec/` | 设计、契约、决策真源；新需求同步更新 |
| `.agent/notes`、`.agent/topics` | 早期构思、调研与专题笔记；重要结论沉淀进 `spec/` |
| `docs/` | 面向插件开发者的操作指南 |
| `README.md` | 项目入口、快速开始、能力列表 |
| 代码 / 迁移 / 测试 | 行为事实源 |

优先级：**已推送代码/迁移/测试 > `spec/` > `.agent/` 笔记 > 提交历史**。发现不一致时以代码为准补齐 `spec/`；若需求先行，则先改 `spec/`/ADR 再写代码。

## 4. 维护约定（保持轻量）

1. **新需求同步更新**：任何需求、修复或调整，在同一个提交里更新对应文件夹的文档；没改到的文档不用动。不维护单独的变更日志、需求编号、流程清单或模板，保持简单。
2. **变更面映射**：

   | 改动内容 | 更新位置 |
   | --- | --- |
   | 产品定位 / 角色 / 范围 / 术语 | `product/` |
   | 模块 / 依赖 / 槽位 / 运行时 / 部署拓扑 | `architecture/overview.md` |
   | 表 / 列 / 索引 / 迁移 / 状态机 / 保留策略 | `architecture/data-model.md` |
   | 接口 / DTO / 分页 / 鉴权 / 错误码 / 审计动作 | `api/api.md` |
   | 前端页面 / 导航 / 组件库 / 主题 token / 交互 | `frontend/ux.md` |
   | Agent / 技能 / 模板 / 市场 / 会话绑定 | `agents/agents-and-skills.md` |
   | 插件 manifest / 生命周期 / 配置 / 槽位 / SDK | `extensions/extensions-and-slots.md` |
   | 审计 / 脱敏 / 追踪 / 采样 / OTLP / Trace UI | `operations/audit-and-tracing.md` |
   | 认证授权 / 加密 / 上传校验 / 环境变量 | `operations/security-and-config.md` |
   | 测试 / CI / 构建 / 部署 / 发布 | `operations/testing-and-delivery.md` |
   | 架构/技术选型/UI 方向等取舍 | 在 `adr/` 新增 ADR 并更新 `adr/README.md` |
   | 架构图 / 数据流 / 追踪流程 | `architecture/diagrams/*.svg` |

3. **ADR**：影响架构、数据模型、接口契约、安全边界、UI 体系、部署方式的决策，在 `adr/` 新增 `ADR-XXXX-短标题.md`（模板见 [adr/README.md](adr/README.md)）；推翻旧决策用新 ADR 标注 `Superseded by ADR-XXXX`，不删除旧记录。
4. **公开仓库脱敏（红线）**：`spec/` 及所有被 Git 跟踪的文件不得写入真实服务器地址/端口、账号、口令、Token、API Key、私钥、数据库/Redis 连接串；只写环境变量名与占位符。敏感值只放服务器本机或被 `.gitignore` 忽略的本地文件。
5. **版本口径**：当前 `0.0.1-rc.1`，后续 `0.0.1-rc.N`；`spec/README.md`、各文档头与根 `README.md` 保持一致；不自行发版、不打 tag。
