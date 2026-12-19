# ADR 索引（架构决策记录）

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19

> 规则：任何影响架构、数据模型、接口契约、安全边界、UI 体系、部署/交付方式的取舍，都要在 `spec/adr/` 新增 ADR，并在 `spec/MANIFEST.yaml`/`spec/README.md` 登记。已被取代的 ADR 不改正文中的决策，改为追加“被 ADR-XXXX 取代”的状态说明。

## 索引

| 编号 | 标题 | 状态 | 日期 |
| --- | --- | --- | --- |
| [ADR-0001](ADR-0001-microkernel-slots-and-sdks.md) | 微内核 + 14 槽位 + 多语言 SDK | Accepted | 2026-12-18 |
| [ADR-0002](ADR-0002-multi-agent-and-marketplace.md) | 多 Agent、技能组合与市场 | Accepted | 2026-12-19 |
| [ADR-0003](ADR-0003-clean-white-blue-enterprise-ui.md) | 简约白蓝企业 UI 与自维护组件库（取代玻璃主题） | Accepted | 2026-12-19 |
| [ADR-0004](ADR-0004-pagination-and-audit-center.md) | 统一分页与管理员操作审计中心 | Accepted | 2026-12-19 |
| [ADR-0005](ADR-0005-agent-run-tracing-mvp.md) | Agent 运行追踪 MVP（MySQL + Redis Streams + OTLP） | Accepted | 2026-12-19 |
| [ADR-0006](ADR-0006-otlp-protobuf-grpc-sampling-trace-ui.md) | OTLP Protobuf/gRPC、采样与 Trace 详情 UI | Accepted | 2026-12-19 |
| [ADR-0007](ADR-0007-jwt-jti.md) | JWT 增加随机 jti | Accepted | 2026-12-19 |
| [ADR-0008](ADR-0008-extension-config-env-injection.md) | 扩展配置加密存储与环境变量注入 | Accepted | 2026-12-19 |
| [ADR-0009](ADR-0009-spec-meta-repo.md) | 建立 `spec/` 元仓库作为设计真源并强制同步 | Accepted | 2026-12-19 |
| [ADR-0010](ADR-0010-align-spec-repo-with-industry-practices.md) | 对齐业界实践优化 spec 元仓库（宪章/质量属性/需求追溯/自动校验） | Accepted | 2026-12-19 |

## 模板与约定

- 新 ADR 复制 [`_template.md`](_template.md) 为 `ADR-XXXX-短标题.md`（四位编号递增，小写英文与连字符），参考 MADR 精简版：状态/日期/决策者、背景与问题、备选方案、决策、后果（正面/代价/约束）、确认方式、参考。
- 状态生命周期：`Proposed`（提出中）→ `Accepted`（已采纳）｜`Rejected`（否决）｜`Deprecated`（不再使用）｜`Superseded by ADR-XXXX`（被取代，保留记录）。
- 每份被采纳的 ADR 必须在 [11-requirements-traceability.md](../11-requirements-traceability.md) 的“ADR → 需求反查”中登记关联需求。
- 编号连续性与基本章节由 `python scripts/spec-check.py` 校验（`_template.md` 不参与校验）。
