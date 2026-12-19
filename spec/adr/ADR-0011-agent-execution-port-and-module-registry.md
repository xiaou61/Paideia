# ADR-0011 · 泛化 Agent 执行端口与模块注册表/能力清单

- 状态：Accepted
- 日期：2026-12-19
- 相关：[agents/agents-and-skills.md](../agents/agents-and-skills.md)、[architecture/overview.md](../architecture/overview.md)、[api/api.md](../api/api.md)、[ADR-0010](ADR-0010-external-agents-runtime-and-sandbox.md)

## 背景

引入外部 Agent 可选模块后，`ChatService` 直接依赖 `ExternalAgentProvider` 并用 `EXTERNAL` 分支判断；如果后续每增加一个可选模块都在主流程里写 `if 模块开启`，内核会被条件分支淹没。同时管理端靠探测模块接口 404 来判断菜单是否显示，前端与模块强耦合。用户要求：后续可能有更多“开启模块流程会变、不开启又是另一条流程”的情况，需要一套更稳的架构与固定的架构检查来防止 AI 生成代码破坏边界。

## 决策

1. **三种变化分类处理**：换实现走 14 槽位/Strategy；旁路能力走 Hook/Contributor（后续按需引入）；换整套执行体走统一的 `AgentExecutionPort` 端口 + 按会话绑定选择，不在核心主流程写模块 if。
2. **泛化执行端口**：`kernel-api` 新增 `AgentExecutionPort`（`kind()`、`isAvailable(workspaceId, refId)`、`start(AgentExecutionRequest, HarnessEventSink)`）、`AgentExecutionRequest`（workspace/session/run、kind、refId、history、attachments）、`AgentCatalogContributor`（向 `/api/v1/agents` 贡献 `AgentCatalogItem`）。`ChatService` 注入 `List<AgentExecutionPort>`，按会话 `agent_kind` 查找端口；`NATIVE` 仍走内核默认 Harness 链路；不再引用 `ExternalAgentProvider`/`ExternalRunRequest`。删除旧 `ExternalAgentProvider`/`ExternalAgentInfo`/`ExternalRunRequest`。
3. **外部模块迁移**：`ExternalAgentService` 改为实现 `ExternalAgentAdminApi + AgentExecutionPort + AgentCatalogContributor`（kind=`EXTERNAL`）；`AgentController` 注入 `List<AgentCatalogContributor>` 聚合目录，不再认识外部模块。
4. **模块注册表与能力清单**：`kernel-api` 新增 `ModuleDescriptor`、`PlatformModule`、`ModuleView`、`CapabilitiesView`、`ModuleCatalog` 端口；`plugento-kernel` 实现 `ModuleRegistry`（启动时校验模块 id 唯一与 `requires` 依赖完整、汇总能力集合）；`plugento-web` 新增 `GET /api/v1/capabilities`（登录可读）。外部模块启用时注册 `PlatformModule` bean（id=`external-agents`，能力=`external-agents`，管理菜单=`external`），关闭时无 bean。管理端改为拉取能力清单决定菜单显隐，不再探测 404；`/api/v1/admin/external-agents/status` 保留供启用后读取默认沙箱/网络信息。
5. **固定架构检查落地**：在现有 `ModularityTest` 基础上新增 `ArchitectureGuardTest`（`kernel-api` 不依赖 Spring/MyBatis；Controller 不直接 import 持久化层；`/api/v1` 写接口必须带 `@AuditAction`，`AuthController` 手动审计白名单；前端业务应用不直接依赖 antd 系列，只通过 `@plugento/ui`）与 `ModuleRegistryTest`；`AdminApiIntegrationTest` 校验默认关闭时能力清单不含外部能力且外部接口 404，`ExternalAgentIntegrationTest` 校验开启时能力清单包含外部模块。

## 后果

- 正面：主流程不再出现外部模块专用分支/类型；新增执行体只需实现 `AgentExecutionPort` 并注册 `PlatformModule`；前端菜单由能力清单统一驱动；架构守卫把关键边界变成可执行测试，AI/贡献者改坏会在 CI 直接失败（本次重构中 `ModularityTest` 立即拦住了 web 直接 import `kernel.module.ModuleRegistry`，促成 `ModuleCatalog` 端口）。
- 代价：多了一组 kernel-api 端口类型与一个 `/capabilities` 接口；`SessionController` 请求字段与数据库 `external_runtime_id` 仍保留兼容命名（未来可进一步统一为通用 `agent_ref`）；Hook（RunGuard/ContextContributor 等）遵循“第二个真实用例出现再加”的原则，本次未预埋。
- 约束：可选模块关闭时不得影响核心行为与测试（默认配置下现有测试必须通过）；新模块只能通过 `.api.` 端口交互，不能跨模块引用内部实现；能力标识保持稳定。

## 备选方案与否决原因

- 继续在 `ChatService` 增加 per-module 分支：每加一个模块都改核心，难以测试与审计，否决。
- 把所有执行体（含 NATIVE）都搬进独立 Executor 实现：改动面大、与现有追踪/确认/上下文逻辑耦合，本次保留 NATIVE 内核链路，仅对非 NATIVE 走端口，否决全量重写。
- 用 Spring Profile 替代模块注册表：能力清单/前端菜单/依赖校验仍需额外机制，且不能表达模块能力，否决。

## 参考

- `spec/architecture/overview.md` §3.1、`spec/operations/testing-and-delivery.md` §8
- 提交：泛化执行端口与模块能力清单重构（见 git 历史）
