# ADR-0001 · 微内核 + 14 槽位 + 多语言 SDK

- 状态：Accepted
- 日期：2026-12-18
- 相关：[architecture/overview.md](../architecture/overview.md)、[extensions/extensions-and-slots.md](../extensions/extensions-and-slots.md)

## 背景

原 Paideia 项目在通用 AI 时代缺乏竞争力，决定整体转向「面向传统企业的插件化 Agent 工作台」并更名 Plugento（仓库内历史包名/目录暂未改，遵循用户的暂缓决定）。企业场景要求：Harness 框架、MCP 平台、模型供应商、存储、策略等核心能力都能替换，并且第三方能用自己熟悉的语言接入。

## 决策

1. 采用**微内核**：`plugento-kernel` 只负责编排、状态机、注册表与持久化；所有可变能力抽象为 `plugento-kernel-api` 中的契约。
2. 固定 **14 个能力槽位**：HARNESS、MCP_HOST、TOOL_PROVIDER、MODEL_PROVIDER、CONTEXT、CHANNEL、TRIGGER、EXECUTOR、FILE_STORAGE、POLICY、IDENTITY、EXTENSION_SOURCE、TELEMETRY、UI；由 `SlotRegistry` 管理登记与 active 绑定，`register` 激活、`offer` 仅登记、`bind` 切换。
3. 后端拆 11 个 Maven 模块（后续新增可选模块 `plugento-external-agent`，共 12 个，见 [ADR-0010](ADR-0010-external-agents-runtime-and-sandbox.md)），`ModularityTest` 在构建期强制依赖方向、无环、跨模块仅访问 `.api.` 包、内核不依赖 builtin。
4. 工具插件统一走 **MCP（stdio / 预留 Streamable HTTP）**，插件目录含 `plugin.json` + MCP server；信任等级 `builtin/verified/community` 决定工具确认策略。
5. 提供多语言 SDK/示例：Python 插件 SDK、TypeScript 插件 SDK、Java 插件 SDK（`sdk/plugin-sdk-java` 与 `plugento-extension-sdk-java`）、渠道 SDK、ACP 外部 Harness、插件 UI SDK。
6. 版本从 `0.0.1-rc.N` 迭代，先跑通 Excel 对账 POC 作为最小闭环。

## 后果

- 正面：能力可替换（槽位拖拽切换）、插件可跨语言、模块边界可测、POC 与扩展路径清晰。
- 代价：每个槽位需要契约 DTO 与装配样板；部分槽位在 rc.1 仅有一个实现；槽位绑定持久化当前以内存注册表为运行真值。
- 约束：新增能力必须走槽位/SDK 机制，不得让内核直接依赖具体插件；依赖规则测试必须持续通过。

## 备选方案与否决原因

- 单体把所有能力写死：无法满足“一切可插拔”，否决。
- 每类扩展各自私有协议：生态与测试成本高；统一到 MCP/ACP/OTLP 等开放协议，否决私有协议。

## 参考

- `backend/plugento-app/src/test/java/io/github/xiaou61/plugento/ModularityTest.java`
- `docs/plugin-development.md`
