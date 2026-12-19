# ADR-0014 · 模型配置保持简单（仅加上下文窗口），高级模型路由作为插件

- 状态：Accepted
- 日期：2026-12-19
- 相关：[architecture/data-model.md](../architecture/data-model.md)、[api/api.md](../api/api.md)、[frontend/ux.md](../frontend/ux.md)、[extensions/extensions-and-slots.md](../extensions/extensions-and-slots.md)、[ADR-0013](ADR-0013-model-picker-and-agent-runtime-image.md)

## 背景

讨论模型配置补齐时，列出了温度、top_p、最大输出、重试、价格、能力标签、模型路由/降级等一长串高级字段。用户明确取舍：**模型配置只简单加一个「上下文窗口」**，不要把所有高级参数塞进内核表单；**模型路由等高级能力单独作为插件/扩展来做**。

## 决策

1. **模型配置只新增上下文窗口字段**：迁移 `V20261219240000__llm_context_window.sql` 给 `llm_profiles` 增加 `context_window INT NOT NULL DEFAULT 128000`；`LlmProfileApi.LlmProfileView/Input` 增加 `contextWindow`；创建缺省 128000，更新不传保持原值，范围 1024~10000000（越界 400）；管理端新增模型弹窗用 `ProFormDigit` 填写（默认 128,000），模型列表展示 `N,NNN tokens`；审计变更快照包含 `contextWindow`。
2. **高级能力不进入内核模型配置**：temperature / top_p、最大输出、重试、价格、能力标签、上下文压缩策略等暂不在 `llm_profiles` 与内置 Provider 表单中扩展。
3. **模型路由等高级能力插件化**：主模型失败降级、多模型路由、限流/熔断、按 Agent 策略选模等，通过 Plugento 的扩展/插件机制（manifest + 槽位/扩展实现，后续可新增模型路由扩展）交付；内核只保留最小模型连接信息与上下文窗口，避免核心表与接口被少数高级场景绑死。

## 后果

- 正面：模型配置表单保持简短；上下文窗口可直接用于后续上下文预算/占用显示/外部底座配置；高级需求不污染内核，可按工作区安装/启停。
- 代价：当前 `context_window` 仅存储与展示，Harness 尚未按窗口做裁剪/压缩；高级参数与路由能力需等对应插件实现。
- 约束：后续若内核需要更多字段，应先评估是否属于所有模型与工作区都必须的基础能力，否则放到插件配置中。

## 备选方案与否决原因

- 一次性把温度、最大输出、重试、价格、能力标签全部加到模型配置：用户认为太重、太工程化，且多数属于特定网关/路由场景，否决。
- 把模型路由做进内核默认 Provider：会让内核依赖具体路由策略且无法按工作区启停，违背微内核+插件化方向，否决。

## 参考

- `backend/plugento-app/src/main/resources/db/migration/V20261219240000__llm_context_window.sql`
- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/application/LlmProfileService.java`
- `frontend/apps/admin/src/App.tsx`（新增模型弹窗 `contextWindow`）
