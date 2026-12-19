# 00 · 产品总览

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19

## 1. 定位

**Plugento** 是面向传统企业的**插件化 Agent 工作台底座**：把企业已有系统（Excel、OA、ERP、财务、IM 等）做成可插拔扩展，业务人员在同一个工作台里用自然语言完成跨系统任务；IT/实施人员通过管理端安装插件、配置密钥与槽位、组合 Agent 与技能。

- 核心架构：**微内核 + 14 个全可替换能力槽位 + 多语言 SDK**
- 核心体验：流式对话、工具调用过程可见、写操作人工确认、文件产出可下载
- 当前阶段：`0.0.1-rc.1`（架构、POC 与核心闭环已完成，持续按 rc.N 迭代）

## 2. 目标用户与角色

| 角色 | 诉求 | 使用入口 |
| --- | --- | --- |
| 业务人员（MEMBER） | 选 Agent/技能、上传文件、一句话完成对账/整理/查询，确认写操作，下载产物 | 工作台 `/` |
| 管理员（ADMIN） | 管理扩展、槽位、模型、Agent/技能市场、成员、运行记录、用量与操作日志 | 管理端 `/admin/` |
| 插件开发者 | 按 SDK 写 MCP 工具插件或自定义槽位实现，配置进插件进程 | `plugins/`、`sdk/`、`docs/plugin-development.md` |
| 运维/实施 | 部署后端+MySQL+Redis，配置环境变量、模型代理与 OTLP 接入 | 环境变量与部署文档 |

权限边界：`AuthFilter` 对 `/api/v1/extensions`、`/api/v1/slots`、`/api/v1/llm-profiles`、`/api/v1/agent-profiles`、`/api/v1/members`、`/api/v1/admin/**` 要求 ADMIN；工作台接口仅要求登录且按用户/工作区隔离数据。

## 3. rc.1 已实现范围

1. **认证与工作区**：本地账号（BCrypt）、HS256 JWT（含随机 `jti`）、不透明 refresh 哈希链 + 重用检测吊销整条 family、成员 ADMIN/MEMBER 管理。
2. **14 个槽位全契约 + 默认实现**，并提供 POLICY（严格确认）与 EXECUTOR（平台线程池）可切换替代实现；槽位绑定落 `capability_bindings`。
3. **插件与扩展生命周期**：manifest 校验、config schema、zip 安装（20MB 上限）、`.versions` 归档、版本历史与回滚、secret 加密（AES-256-GCM）且不回显、配置以 `PLUGENTO_CONFIG_<key>` 注入插件进程、stderr 环形日志（保留 500 行，默认查询 200 行）与健康查询。
4. **多 Agent 与市场**：5 个内置 Agent 模板、5 个技能模板、Agent 技能组合、会话绑定 Agent、Agent 图标上传（PNG/JPG/WebP/GIF，1MB，公开缓存读取）、技能 CRUD。
5. **POC 与工具链**：Excel 对账插件（读表/比对/写差异表）、text-tools 示例插件、MCP stdio 与 Streamable HTTP 客户端、ToolGateway/PolicyProvider/ConfirmationGate、ArtifactCollector、文件上传与下载。
6. **管理端**：分组导航（智能体/能力接入/运行治理/组织管理）、9 个页面、统一分页 `PagedTable`、操作日志中心与详情抽屉、运行详情（Trace 瀑布/事件/审计 Tabs）。
7. **审计**：登录/登录失败/refresh/refresh 失败/logout + 所有 `@AuditAction` 写操作；脱敏请求参数与 before/after 差异；关键事件 `workspace_id=0` 全局可见。
8. **Agent 运行追踪**：`trace_runs/trace_spans/trace_events` + 独立 Trace 连接池；热路径 `TraceRecorder` → 有界队列/Redis Streams → `TraceWorker` 批量写；分级采样（默认 0.2）；OTLP HTTP JSON/Protobuf + gRPC 4317；7/30/90 天清理；管理端追踪详情与审计互链。
9. **SDK**：Java 扩展 SDK、Python/TS/Java 插件 SDK、渠道 SDK、UI SDK + `@plugento/plugin-ui`、ACP Harness 适配说明。
10. **CI**：GitHub Actions 三个 job——后端测试（MySQL 8 service）、前端构建与多语言 SDK 检查、spec 元仓库与文档校验（`scripts/spec-check.py`）。

## 4. 明确不在 rc.1 范围 / 后续候选

- 真实外部 ACP agent（如 goose）生产联调（已有 fake ACP agent 测试与适配说明）
- 跨用户/远程 Agent & 插件市场下载、计费、组织多租户隔离
- ClickHouse 追踪存储替换（TraceStore 接口已预留；当前只用 MySQL）
- 通道/触发器/执行器的深度第三方实现（企业微信/钉钉/飞书、定时/事件触发、容器沙箱执行器）
- 自动化端到端测试与压测脚本、SLO 基线
- 管理端可视化配置采样率（当前用环境变量）
- 扩展配置注入后动态重启已有插件进程（保存配置后懒重连已实现，运行中的长连接需下次调用生效）

## 5. 核心原则

完整条款与修订程序见 [CONSTITUTION.md](CONSTITUTION.md)。摘要：

1. **微内核稳定，能力全可插拔**：内核只依赖 `kernel-api`；内置实现与第三方走同一 `SlotRegistry` 路径。
2. **进程与权限边界清晰**：工具调用统一经 ToolGateway（策略判定 → 人工确认 → 执行 → 产物登记 → 事件推送）。
3. **审计与追踪分离**：`audit_logs` 低频强一致不采样；运行追踪高频异步可采样可降级，通过 `run_id/session_id` 关联。
4. **企业级白蓝简约 UI**：所有业务页面只从 `@plugento/ui` 导入组件；玻璃拟态主题已否决，回归纯白/浅灰蓝简约风格。
5. **公开仓库零敏感信息**：凭据、密钥、真实服务器地址只存在服务器本机或被忽略本地文件；仓库只记录环境变量名与占位符。
6. **规格是真源**：需求、契约、决策、过程与限制同步记录在 `spec/`，由 `scripts/spec-check.py` 自动校验。

## 6. 版本策略

- 当前版本：`0.0.1-rc.1`；后续按 `0.0.1-rc.N` 迭代；候选范围与毕业标准见 [ROADMAP.md](ROADMAP.md)。
- 文档/代码/部署保持同一提交口径；不自行发版，提交推送由用户决定发布。
- 实现过程见 [process/implementation-log.md](process/implementation-log.md)；对外变更记录见根 [CHANGELOG.md](../CHANGELOG.md)。

## 7. 系统上下文、约束与成功度量

**系统上下文**：

```
业务人员/管理员/插件开发者/运维
        │ 浏览器（工作台 /、管理端 /admin/）· 插件 SDK · 运维命令
        ▼
[Plugento 后端 + 静态前端] ◄── 反向代理（同源 /api、/v1/traces）
   ├── MySQL 8：业务数据（账号/会话/Run/扩展/审计）+ trace_* 表
   ├── Redis/Valkey（可选）：Trace Streams 消费组；缺失时退回有界内存队列
   ├── LLM Provider（OpenAI 兼容，可经代理）
   ├── 插件子进程（Python 等 MCP stdio）与数据目录 data/{files,artifacts,extensions}
   └── 外部 OTLP 客户端（HTTP JSON/Protobuf 与 gRPC 4317）
```

**关键约束**：Java 25 + Spring Boot 4.1.1 + MySQL 8；前端 pnpm workspace + React + Ant Design 6 / Ant Design X 2 / ProComponents 3；开放协议 MCP、ACP、OTLP/OpenTelemetry GenAI；公开仓库不得含真实凭据/地址；数据库测试使用远程共享测试库且同一时刻只跑一轮；仅部署运维指定的单一服务器；不自行发版。完整约束见 [10-quality-attributes.md](10-quality-attributes.md) §4。

**成功度量（当前阶段）**：

- POC：上传两张 Excel → 调用插件按主键比对 → 人工确认写入 → 生成差异表 Artifact 并下载（`ExcelReconcilePocTest` + 部署自测）。
- 可插拔：14 槽位有契约与可切换实现；新增工具插件无需改内核（`ModularityTest` + 插件加载测试）。
- 可治理：所有写接口与认证事件进入审计；管理端 9 页列表统一分页。
- 可观测：Run 轨迹异步落库且不阻塞主流程；OTLP 外部上报可用；分级保留生效。
- 可交付：CI 3 个 job 绿；`spec-check.py` 通过；已知限制在质量文档诚实记录。
- 下一阶段：压测基线与 SLO（见 [ROADMAP.md](ROADMAP.md) `REQ-OPS-02`）。
