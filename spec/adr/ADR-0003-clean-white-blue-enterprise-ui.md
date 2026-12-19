# ADR-0003 · 简约白蓝企业 UI 与自维护组件库（取代玻璃主题）

- 状态：Accepted（取代曾短暂实现的玻璃拟态主题）
- 日期：2026-12-19
- 相关：[04-frontend-ux.md](../04-frontend-ux.md)

## 背景

用户要求“简约企业级、白蓝风格”的界面，并希望团队维护自己的组件库、尽量复用开源 UI 库。第一版美化曾按用户要求尝试玻璃拟态（提交 `f9195788`），实际查看后用户明确否决（“算了还是不要那种玻璃质感了”），并给出 Magpie / OpenViking 一类“简约白色或白蓝”的气质参考。

## 决策

1. 整体改为**简约白蓝企业风**：纯白卡片、`#f5f7fb` 画布、细边框 `#e2e8f0`、轻阴影、主色 `#2563eb`，不使用毛玻璃与重渐变。
2. `@plugento/ui` 作为自维护组件库入口，统一二次导出 Ant Design 6、Ant Design X 2、ProComponents 3 与图标，业务应用禁止直接依赖底层库。
3. 主题令牌集中在 `packages/ui/src/theme.tsx` 与 `packages/ui/styles/base.css`，业务页面不写样式覆盖。
4. 自研组件只补缺口：`PagedTable`（统一分页表格）、`AgentIcon`（图片/emoji 回退）、`PlugentoProvider`。
5. 同时补充 Agent 图标上传能力（`/api/v1/agent-profiles/icon` + 公开 `/api/v1/agent-icons/{fileName}`），改善多 Agent 识别度。

## 后果

- 正面：视觉统一、组件库可控、后续换肤只改 token；开源库能力直接复用。
- 代价：主题覆盖仍需随 AntD 大版本升级回归；玻璃主题提交保留在历史中但不再使用。
- 约束：UI 相关变更必须更新 `04-frontend-ux.md`；如再次调整视觉方向须新增 ADR。

## 备选方案与否决原因

- 玻璃拟态：实际观感不佳、与“企业级”气质不符，已否决。
- 纯自研组件库：成本高、可访问性与复杂表格能力不足，否决。

## 参考

- `frontend/packages/ui/`
- 提交 `f9195788`（玻璃主题，被取代）、`08bf4117`（白蓝主题 + 图标上传）
