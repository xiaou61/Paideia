# ADR 索引（架构决策记录）

> 规则：任何影响架构、数据模型、接口契约、安全边界、UI 体系、部署/交付方式的取舍，都要在 `spec/adr/` 新增 ADR 并更新本索引。已被取代的 ADR 不改正文中的决策，改为追加“被 ADR-XXXX 取代”的状态说明。

| 编号 | 标题 | 状态 | 日期 |
| --- | --- | --- | --- |
| [ADR-0001](ADR-0001-microkernel-slots-and-sdks.md) | 微内核 + 14 槽位 + 多语言 SDK | Accepted | 2026-12-18 |
| [ADR-0002](ADR-0002-multi-agent-and-marketplace.md) | 多 Agent、技能组合与市场 | Accepted | 2026-12-19 |
| [ADR-0003](ADR-0003-clean-white-blue-enterprise-ui.md) | 简约白蓝企业 UI 与自维护组件库（取代玻璃主题） | Accepted | 2026-12-19 |
| [ADR-0004](ADR-0004-pagination-and-audit-center.md) | 统一分页与管理员操作审计中心 | Accepted | 2026-12-19 |
| [ADR-0005](ADR-0005-agent-run-tracing-mvp.md) | Agent 运行追踪 MVP（MySQL + Redis Streams + OTLP） | Accepted | 2026-12-19 |
| [ADR-0006](ADR-0006-otlp-protobuf-grpc-sampling-trace-ui.md) | OTLP Protobuf/gRPC、采样与 Trace 详情 UI | Accepted | 2026-12-19 |
| [ADR-0007](ADR-0007-jwt-jti.md) | JWT 增加随机 jti | Superseded by ADR-0017 | 2026-12-19 |
| [ADR-0008](ADR-0008-extension-config-env-injection.md) | 扩展配置加密存储与环境变量注入 | Accepted | 2026-12-19 |
| [ADR-0009](ADR-0009-spec-meta-repo.md) | 建立 `spec/` 元仓库作为设计真源并强制同步 | Accepted | 2026-12-19 |
| [ADR-0010](ADR-0010-external-agents-runtime-and-sandbox.md) | 外部 Agent 独立成可选模块（连接器 + 沙箱，不使用槽位） | Accepted | 2026-12-19 |
| [ADR-0011](ADR-0011-agent-execution-port-and-module-registry.md) | 泛化 Agent 执行端口与模块注册表/能力清单 | Accepted | 2026-12-19 |
| [ADR-0012](ADR-0012-agent-runtime-base-docker-sandbox.md) | Agent 通过 runtime_kind 选择运行底座（外部底座走 Docker 云端沙箱） | Accepted | 2026-12-19 |
| [ADR-0013](ADR-0013-model-picker-and-agent-runtime-image.md) | 管理端模型列表弹窗选择 + 内置外部底座统一镜像 | Accepted | 2026-12-19 |
| [ADR-0014](ADR-0014-model-config-context-window-and-routing-plugin.md) | 模型配置仅加上下文窗口，高级模型路由作为插件 | Accepted | 2026-12-19 |
| [ADR-0015](ADR-0015-model-routing-gateway-mvp.md) | 模型路由网关 MVP（Go + SQLite + 实时流转图） | Accepted | 2026-12-19 |
| [ADR-0016](ADR-0016-embedded-gateway-admin-via-backend-proxy.md) | 网关管理页无感嵌入 Plugento 管理端（JWT + 后端代理注入内部 Token） | Accepted | 2026-12-19 |
| [ADR-0017](ADR-0017-opaque-session-cookie-auth.md) | 服务端不透明会话 + HttpOnly Cookie 认证（取代 JWT localStorage） | Accepted | 2026-12-19 |

## 模板

新增文件命名为 `ADR-XXXX-短标题.md`（编号递增，小写英文与连字符），复制下面结构填写：

```markdown
# ADR-XXXX · 标题

- 状态：Proposed | Accepted | Superseded by ADR-XXXX | Deprecated
- 日期：YYYY-MM-DD
- 相关：[对应规格](../product/overview.md)（按实际主题替换为对应文档链接）

## 背景
## 决策
## 后果（正面 / 代价 / 约束）
## 备选方案与否决原因
## 参考
```
