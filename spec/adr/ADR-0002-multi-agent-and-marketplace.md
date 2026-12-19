# ADR-0002 · 多 Agent、技能组合与市场

- 状态：Accepted
- 日期：2026-12-19
- 相关：[05-agents-skills-marketplace.md](../05-agents-skills-marketplace.md)

## 背景

早期实现只有单默认 Agent 配置，所有会话共享同一个系统提示词；用户明确要求多 Agent：有 Agent 市场、技能市场，Agent 由技能组合而成，工作台可选择 Agent，管理端导航分类展示、槽位可视化拖拽并使用中文。

## 决策

1. `agent_profiles` 扩展为多 Agent 模型：`category`、`icon`（emoji 或上传 URL）、`skill_keys_json`、`model_profile_id`、`is_default`、`enabled`，工作区维度隔离。
2. Agent 市场 = 管理端页面 + **官方模板安装**：`AgentProfileService.TEMPLATES` 内置 5 个模板（通用办公助手、Excel 对账专员、文本洞察助手、财务审阅助手、需求分析助手）；安装为复制到工作区，不保留模板引用。
3. 技能市场 = 插件技能 + 工作区自定义技能 + 技能模板（5 个：会议纪要整理、周报生成、表格数据清洗、商务邮件润色、合同要点审阅）；技能是提示词模板，不授予工具权限。
4. 会话创建可传 `agentProfileId`，缺省取默认 Agent；`POST /sessions/{id}/runs` 时合并「Agent 绑定技能 + 本次临时 `skillKey`」去重后注入系统提示词；运行期 Agent 不存在则回退默认 Agent。
5. 新增工作台 `GET /api/v1/agents` 仅返回启用 Agent；`AgentIcon` 组件统一展示，支持管理员上传图标（PNG/JPG/WebP/GIF ≤1MB，magic 校验，公开缓存读取 URL）。
6. 管理端导航按 4 组 9 页重构；槽位按 4 组中文卡片展示并支持拖拽/点击切换。

## 后果

- 正面：一个工作区可服务多角色；模板降低配置成本；技能与 Agent 解耦后便于复用；导航与槽位更易理解。
- 代价：多了一张技能表与多套 CRUD/模板接口；删除 Agent 需要运行期回退；技能 Key 不能与插件技能冲突。
- 约束：模板为代码内置常量，不做远程市场；新增模板需更新规格与测试。

## 备选方案与否决原因

- 远程公共市场/插件商店：rc.1 无签名与审核体系，安全风险高，延后并另立 ADR。
- 把技能做成可执行工具：混淆提示词与权限边界，否决。

## 参考

- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/application/AgentProfileService.java`
- `backend/plugento-kernel/src/main/java/io/github/xiaou61/plugento/kernel/application/SkillAdminService.java`
- 迁移 `V20261219120000__agent_market.sql`、`V20261219160000__agent_icon.sql`
