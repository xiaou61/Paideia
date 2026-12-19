# 需求规格模板（Feature Spec Template）

> 状态：模板 · 版本：`0.0.1-rc.1` · 更新：2026-12-19
> 参考 Rust RFC / Kubernetes KEP / GitHub Spec Kit 的精简版。复制本模板到对应域文档追加章节，或在 `.agent/` 起草后再沉淀进 `spec/`。**先写规格再实现**；完成后把结论合并到 `00`–`11` 对应文档，并追加到 `implementation-log.md` 与根 `CHANGELOG.md`（如对外可见）。
> 约束：不得违反 [CONSTITUTION.md](../CONSTITUTION.md)；有取舍必须新增 ADR（模板 [adr/_template.md](../adr/_template.md)）。

## 0. 元数据

| 字段 | 值 |
| --- | --- |
| 需求编号 | `REQ-<域>-<NN>`（新增或引用 [11-requirements-traceability.md](../11-requirements-traceability.md)） |
| 状态 | Draft ｜ Proposed ｜ Accepted ｜ Implemented ｜ Superseded（生命周期） |
| 日期 / 提议人 | YYYY-MM-DD / 角色或姓名 |
| 目标版本 | `0.0.1-rc.N`（见 [ROADMAP.md](../ROADMAP.md)） |
| 关联 ADR | ADR-XXXX / 无 |
| 需要更新的规格 | 01 / 02 / 03 / 04 / 05 / 06 / 07 / 08 / 09 / 10 / 11 / ROADMAP / CHANGELOG / diagrams |

## 1. 摘要（Summary）

一段话说明：解决什么问题、为谁解决、做成后是什么样。

## 2. 背景与动机（Motivation）

- 当前行为与痛点：
- 为什么现在做：
- 用户故事 / 使用场景（至少 1 个具体例子）：
  - 作为 <角色>，我希望 <能力>，以便 <价值>。
- 先例 / 参考资料（Prior art，可引用 [REFERENCES.md](../REFERENCES.md) 或 `.agent/topics/`）：

## 3. 目标与非目标

### 3.1 目标（Goals）

- 可验证的目标 1：
- 可验证的目标 2：

### 3.2 非目标（Non-Goals）

- 本轮明确不做：
- 约束检查：是否涉及公开仓库脱敏、不部署旧服务器、不碰本机 MySQL、不自行发版等长期约束？

## 4. 方案（Proposal）

### 4.1 领域与数据

- 新增/修改表、字段、索引、迁移文件（`V<14位时间戳>__desc.sql`）：
- 状态机 / 不变式：
- 保留或清理策略：
- 兼容性与回填：

### 4.2 接口

| 方法 | 路径 | 权限 | 请求 | 响应 | 分页 | 审计动作 |
| --- | --- | --- | --- | --- | --- | --- |
|  |  |  |  |  |  |  |

- 错误码与边界输入：
- SSE / OTLP / 事件变化（如有）：

### 4.3 后端流程与架构

- 涉及模块 / 槽位 / 端口（跨模块只能 import `.api.`）：
- 事务边界、异步/队列、幂等与并发：
- 错误处理与降级：

### 4.4 前端与交互

- 页面/入口、组件库新增或复用（只从 `@plugento/ui` 导入）：
- 空态 / 加载 / 错误态 / 分页（`PagedTable` 或统一分页器）：
- 中文文案与基本可访问性：

### 4.5 审计与追踪

- 新增/修改的审计动作与脱敏字段：
- Trace span/event 类型、采样与保留影响：
- OTLP 映射字段（如有）：

### 4.6 安全、配置与兼容

- 新增环境变量（名称、默认值、是否敏感；同步 `application.yml` / `08` / `.env.example`）：
- 权限/角色变化：
- 上传/解压/密钥/脱敏风险：
- 升级/回滚策略与版本偏差（Upgrade/Downgrade）：

### 4.7 可观测性与故障处理

- 如何判断功能在运行（日志/审计/事件/管理端可见性）：
- 关键失败模式、检测方式、缓解与排查：
- SLO/SLI 影响（如有；同步 [10-quality-attributes.md](../10-quality-attributes.md)）：

## 5. 风险与备选方案

### 5.1 风险与缓解

| 风险 | 可能性/影响 | 缓解措施 | 是否需 ADR |
| --- | --- | --- | --- |
|  |  |  |  |

### 5.2 备选方案与否决原因

- 方案 B：……（否决原因）
- 方案 C：……（否决原因）

## 6. 测试计划（Test Plan）

- 单元测试（纯逻辑）：
- 集成测试（真实 MySQL / 插件进程 / HTTP / OTLP）：
- 前端构建 / SDK 检查 / 文档校验：
- 手工或浏览器自测（不记录真实地址与凭据）：
- 需要更新的既有测试：

## 7. 验收标准与完成定义（Definition of Done）

- [ ] 功能验收（逐条可验证、可度量）：
- [ ] 权限验收（未登录 401、非管理员 403、跨用户不可见）：
- [ ] 审计/追踪/脱敏验收（如适用）：
- [ ] 自动化测试通过（列出测试类/用例名）：
- [ ] `python scripts/spec-check.py` 通过；CI 三个 job 绿：
- [ ] 文档同步：关联规格、`11-requirements-traceability.md`、`10-quality-attributes.md`（如涉及）、`ROADMAP.md`（如涉及）、`CHANGELOG.md`（对外可见时）、`MANIFEST.yaml`、ADR 索引、`implementation-log.md` 已更新
- [ ] 无敏感信息进入被跟踪文件；未提交忽略文件

## 8. 未决问题与未来可能性

- 未决问题（`[NEEDS CLARIFICATION: 具体问题]`；不要用猜测填补）：
- 本轮范围外但相关的未来可能性（写入 [ROADMAP.md](../ROADMAP.md) 而非现在实现）：

## 9. 实现结果（完成后回填）

- 状态：Implemented / Superseded / Deferred
- 关联提交：
- 验证结果（测试、构建、CI、部署自测摘要）：
- 实际与规格的偏差（如有，说明原因并回写规格/ADR）：
- 遗留问题 / 后续事项（同步技术债台账）：
