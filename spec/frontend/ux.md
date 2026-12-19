# 04 · 前端与用户体验

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19

## 1. 设计方向

- **简约白蓝企业风**：纯白卡片 + `#f5f7fb` 浅灰蓝画布 + 细边框（`#e2e8f0`）+ 克制的轻阴影，主色 `#2563eb`；不使用毛玻璃/渐变叠层。
- **少自研、多复用开源**：业务页面只用 `@plugento/ui` 导出的组件，底层为 Ant Design 6、Ant Design X 2（对话类）、ProComponents 3（ProTable/ProForm/ProLayout 等）；自研仅在通用库缺口处（`PagedTable`、`AgentIcon`、主题 token）。
- **组件库即产品资产**：`@plugento/ui` 是团队自己维护的组件库入口，所有应用禁止直接依赖 antd/ant-design-x/pro-components，统一由它二次导出。
- **中文优先**：管理端分组、槽位、审计动作、错误提示均为中文；AntD/X locale 统一 zh_CN。

## 2. `@plugento/ui` 设计令牌

令牌集中在 `frontend/packages/ui/src/theme.tsx`（`plugentoTheme` + `PlugentoProvider`），全局样式变量在 `frontend/packages/ui/styles/base.css`。

| 类别 | 令牌 |
| --- | --- |
| 主色/状态 | primary `#2563eb`、success `#16a34a`、warning `#d97706`、error `#dc2626` |
| 背景 | base/container `#ffffff`、layout `#f5f7fb`、fillAlter `#f8fafc`、fillSecondary `#f1f5f9` |
| 文字 | 主 `#0f172a`、次 `#475569`、辅助 `#64748b` |
| 边框 | `#e2e8f0`、次级/分割线 `#eef2f7` |
| 圆角 | 基础 10、大 14、小 8 |
| 阴影 | `0 1px 2px rgba(16,24,40,.04), 0 4px 12px rgba(16,24,40,.04)` |
| 字体 | `'Inter','PingFang SC','Microsoft YaHei','Segoe UI',system-ui,...`，14px |
| 控件高度 | 36；顶栏 64 |
| 导航 | 悬浮 `#f5f8ff`/`#1d4ed8`；选中 `#eef4ff`/`#1d4ed8`；分组标题 12px `#94a3b8` |

组件级调整（Layout/Menu/Table/Card/Modal/Drawer/Button/Input/Select/Tabs/Pagination/Message）同文件维护；修改主题只改这里，不在业务页面写样式覆盖。

### 2.1 通用组件

- **`PagedTable`**：基于 `ProTable`，默认每页 10、可选 10/20/50、显示总数（`共 N 条`）、快速跳页；所有管理端列表页必须使用。导出 `DEFAULT_PAGE_SIZE`、`PAGE_SIZE_OPTIONS`。
- **`LoginShell`**：系统工作台与管理端共用的登录页外壳（白蓝分栏企业风）：左侧深蓝渐变品牌区（品牌 mark、胶囊标语、主标题/说明、能力特性列表、底部流动 SVG 路径动画与脚注），右侧浅色表单区（白色登录卡 + 品牌 mark + 标题/副标题 + 表单插槽 + 版权行）；支持 `features`、动态插槽与 `<900px` 单列响应式、`prefers-reduced-motion` 关闭动画。
- **`AgentIcon`**：`icon` 为 `/...`、`http(s)://...` 时渲染图片（`<img>` 裁剪圆角），否则按 emoji/文本渲染，空值回退 `🤖`；尺寸通过 `size` 控制。
- **`PlugentoProvider`**：包裹 `XProvider(theme, locale)` 与 AntD `App`。
- 其他从开源库二次导出：`Layout/Menu/Table/Form/Modal/Drawer/Tabs/Timeline/Upload/...`、`Bubble/Conversations/Sender/Welcome/ThoughtChain/Attachments/Prompts`、`ProTable/ModalForm/ProForm*/ProCard/PageContainer/QueryFilter/ProLayout`、全部 `@ant-design/icons`。
- 图标上传后端接口：`POST /api/v1/agent-profiles/icon`，返回 `/api/v1/agent-icons/<uuid>.<ext>` 公开 URL。

## 3. 包结构

```
frontend/
  pnpm-workspace.yaml
  package.json
  apps/web      → @plugento/web     工作台（Vite）
  apps/admin    → @plugento/admin   管理端（Vite）
  apps/gateway  → @plugento/gateway-ui 模型路由网关管理端（Vite，产物输出到 gateway/internal/web/dist）
  packages/core → @plugento/core    apiRequest / apiLogin / uploadForm / streamSse / 类型（Cookie 会话，无 Token 存取）
  packages/ui   → @plugento/ui      组件库与主题
  packages/plugin-ui → @plugento/plugin-ui iframe 插件 UI 宿主
```

- 构建/校验：`cd frontend && pnpm -r build`（各包 `tsc` + Vite build）。
- 开发代理：Vite dev server 将 `/api` 代理到后端（默认本地 `http://localhost:8080`，可用环境变量覆盖）；生产由 nginx 同源反代，无需配置 API 基地址。
- 会话：浏览器不保存任何 Token（并清理旧版 `plugento.accessToken` localStorage 残留）；`apiRequest` / `uploadForm` / `streamSse` / 下载均使用 `credentials: 'same-origin'` 自动携带 HttpOnly Cookie；页面加载调用 `/api/v1/auth/me` 恢复登录态，401 回到登录页；退出调用 `/api/v1/auth/logout` 吊销会话并清 Cookie。

## 4. 工作台（`apps/web`）

单页三栏/两区结构（`App.tsx`）：

1. **左侧栏 264px（Hermes 风格按 Agent 分组）**：顶部品牌 + 退出、全宽「新会话」按钮（使用当前选中的 Agent）；下方 `Agents` 列表按 Agent 分组：每个 Agent 是一张卡片（`AgentIcon`、名称、外部标签、`N 个对话`、该 Agent 下新建会话的 `+` 按钮、展开/收起箭头），当前 Agent 卡片蓝底高亮；卡片下方缩进展示该 Agent 的会话行（小圆点、标题单行省略、相对时间 `刚刚 / N分钟前 / N小时前 / N天前 / MM-DD`），当前会话浅蓝高亮；点击 Agent 卡片切换新会话目标 Agent；底部为用户信息卡（姓名 · 角色）。会话一次请求 `page=1&size=100` 后按 `agentProfileId` 分组，侧栏不再分页；没有 Agent 归属的会话归入「其他对话」组。
2. **顶栏**：当前会话标题；当前 Agent 的图标/名称/分类/绑定技能；右侧运行状态徽标（运行中/就绪）。
3. **聊天主区**：空状态 `Welcome`；消息 `Bubble`、流式增量；工具卡片 `ThoughtChain`（工具名、执行中/完成/失败、参数 JSON 折叠）；确认卡（工具名/参数/同意或拒绝按钮，调用 `POST /runs/{id}/confirm`）；输入区 `Sender` + 技能可勾选标签（选中一个，可取消）+ 附件上传列表 + 发送/取消运行。
4. **产物/文件区**：上传附件、Agent 生成的 Artifacts，可下载（`GET /files/{id}/content`）。

交互流程：登录 → 加载 `/agents`、`/skills`、最近 100 条会话并按 Agent 分组 → 新建或打开会话 → 输入/选技能/传附件 → `POST /sessions/{id}/runs` → 订阅 `GET /runs/{id}/events` SSE，按事件类型更新消息、工具卡片、确认卡、产物 → `run.finished` 结束并刷新会话列表。确认卡使用严格策略时必现，未确认前 Run 停留 `WAITING_CONFIRMATION`。

运行底座：Agent 卡片对 `runtimeKind !== 'NATIVE'` 的 Agent 显示「外部」标签；新建会话始终发送 `agentProfileId`（顶部「新会话」用当前 Agent，卡片上的 `+` 直接在该 Agent 下创建）；顶栏展示 `外部 Agent · 底座：<runtimeKind>`，隐藏技能标签并提示由 Docker 云端沙箱独立执行；流式回复与 ACP 工具卡片复用同一消息流/执行过程组件。

## 5. 管理端（`apps/admin`）

### 5.1 布局与导航

自建侧栏 + 顶栏布局（`Layout.Sider` 白底、`Layout.Header` 64px）；侧栏菜单**按业务域分组**（`MENU_ITEMS`）：

| 分组 | 页面 key | 中文名 |
| --- | --- | --- |
| 智能体 | `agents` | Agent 市场 |
| 智能体 | `skills` | 技能市场 |
| 能力接入 | `models` | 模型配置 |
| 能力接入 | `slots` | 槽位绑定 |
| 能力接入 | `extensions` | 扩展管理 |
| 运行治理 | `runs` | 运行记录 |
| 运行治理 | `usage` | 用量统计 |
| 运行治理 | `logs` | 操作日志 |
| 组织管理 | `members` | 成员管理 |
| 能力接入（条件显示） | `gateway` | 路由网关（仅当能力清单含 `model-gateway` 时出现在导航中；页面复用 `@plugento/gateway-admin`） |
| 能力接入（条件显示） | `external` | 运行底座（仅当外部 Agent 模块开启时出现在导航中） |

顶部展示当前页面标题/说明、管理员身份与退出；未登录展示 `LoginShell`（左侧品牌与控制台能力介绍、右侧管理员登录表单）。顶栏内容与页面主体同宽居中（`max-width: 1480px`，左右 24px 内边距）；主体背景 `#f5f7fb`，页面统一采用白底面板/卡片。

### 5.2 页面清单

| 页面 | 核心内容 | 组件要点 |
| --- | --- | --- |
| Agent 市场 | 工作区 Agent 卡片网格（默认/分类标签、描述、技能组合、提示词预览、编辑/设为默认/删除）；5 个官方模板卡片安装；新建/编辑（名称、图标 emoji 或上传图片、分类、描述、系统提示词、模型 Profile、绑定技能多选、默认/启用） | `SectionHead` 区块标题 + 计数胶囊、`AgentIcon`、等高 `Card` 网格（底部操作对齐）、`ModalForm`、Upload 图标（≤1MB，magic 校验） |
| 技能市场 | 工作区技能卡片（插件/自定义、启停、Key、说明与提示词预览、编辑/删除或只读提示）+ 统一分页条；5 个技能模板卡片（已安装/可安装、一键安装） | `SectionHead`、等高卡片网格、`plugento-card-pagination` 分页条（总数 + 每页条数 + 分页器）、`ModalForm` |
| 模型配置 | 模型分页、新增/编辑/删除、默认标识、上下文窗口（tokens，默认 128000）、`hasApiKey`（密钥不回显）；新增/编辑模型弹窗的「模型」字段右侧有「获取模型」按钮：按当前 Base URL + API Key 调用后端 `POST /api/v1/llm-profiles/models`，在弹窗中搜索/点选模型并回填 | `ListPanel`（标题/提示/右侧「新增模型」）+ `PagedTable` + `ModalForm` + `LlmModelPickerField`（`ProFormDependency` + 选择弹窗）+ `ProFormDigit`（上下文窗口） |
| 槽位绑定 | 14 个槽位按 4 组中文卡片展示（执行内核 / 模型与工具 / 存储与身份 / 策略与观测），当前实现高亮，可**拖拽**候选项到槽位卡片或点击切换；中文说明 | `SectionHead` 分组标题、等高 `Card`、原生 HTML5 拖拽 |
| 扩展管理 | 扩展分页（启用/停用、信任等级、内置标记）；zip 安装（≤20MB）；配置抽屉（按 manifest config schema 动态字段，secret 不回显留空保持）；日志/健康抽屉（stderr 环形日志、lastError、连接状态）；版本历史与回滚 | `ListPanel`（右侧「安装插件 zip」）+ `PagedTable`（ID 单行省略、操作统一链接按钮）+ Drawer、动态 Form |
| 运行记录 | 运行分页（状态、Token 右对齐、时间、错误、详情）；详情 820px 抽屉三 Tabs：**步骤**（瀑布图 + 时间线，含耗时/状态/摘要）、**事件**、**审计日志**；可从审计再跳到运行追踪 | `ListPanel` + `PagedTable` + Drawer、Tabs、Timeline、瀑布条 |
| 用量统计 | 顶部 4 个统计卡（模型调用次数、Prompt Tokens、Completion Tokens、平均耗时 ms，千分位格式化，图标 + 24px 数值）；明细分页（Token 列右对齐） | `plugento-stat-grid`/`plugento-stat-card`、`ListPanel` + `PagedTable` |
| 操作日志 | 统一审计分页：动作中文筛选、关键字、成功/失败、重置筛选；列含时间/操作人/动作/目标/请求/结果/IP/错误信息/详情；**查看**详情抽屉（请求 JSON 脱敏、变更前后 diff、错误、UA）；审计详情中可“查看运行追踪”互链 | `ListPanel`（`filters` 行内筛选）+ `PagedTable`（长文本省略 + tooltip）+ Drawer、Descriptions、`<pre>` |
| 成员管理 | 成员分页、新增（用户名/密码≥8/显示名/角色）、移除 | `ListPanel`（右侧「新增成员」）+ `PagedTable` + `ModalForm` |
| 路由网关（条件显示） | 能力清单含 `model-gateway` 时可见：顶部内部子导航（流转图 / Provider 与 Key / 模型路由 / 客户端 Key / 请求日志）+ 对应页面；无独立登录，复用 Plugento 管理端 JWT，经 `/api/v1/admin/gateway/**` 代理到内网 Go 网关 | `@plugento/gateway-admin` 的 `GatewayAdminPanel` + `GatewayClientProvider`（`baseUrl=/api/v1/admin/gateway`）；菜单显隐由 `GET /api/v1/capabilities` 的 `model-gateway` 能力决定 |
| 运行底座（条件显示） | 模块开启时可见：运行底座分页（名称/Key、协议与沙箱、权限档、命令/镜像、状态、编辑/删除）；新增/编辑底座弹窗（底座 Key/名称/图标/分类/简介/Docker 容器内启动命令/Docker 镜像/权限档/env/secretEnv/启用） | `ListPanel` + `PagedTable` + `ModalForm`；菜单显隐由 `GET /api/v1/capabilities` 的 `external-agents` 能力决定；仅能力存在时加载运行底座与 `/status` |

### 5.3 统一版式规范（管理端）

- **列表页**：统一使用 `ListPanel` 白底面板（圆角 14px、细边框、轻阴影），面板头部左侧为标题 + 12px 说明，右侧为主操作按钮（新增/安装/上传）；需要筛选时使用面板内 `.plugento-list-filters` 行；表格使用 `PagedTable` 并隐藏自带工具栏（不传 `headerTitle`/`toolBarRender`），避免页面标题与表头重复。
- **表格**：表头 12px 灰色加粗、正文 13px；操作列统一为 `size="small" type="link"` 按钮；长 ID/URL/路径/错误信息单行省略并带 tooltip；数量列右对齐并千分位显示；固定合理列宽并配置 `scroll.x` 防挤压。
- **卡片页（Agent/技能市场）**：用 `SectionHead` 统一区块标题、说明与操作；卡片网格 `Row gutter=[16,16] align="stretch"`，卡片 `height:100%` 且内部 flex 纵向布局，描述/技能/提示词区固定最小高度，操作按钮通过 `margin-top:auto` 底部对齐，保证同排卡片等高、按钮齐平。
- **用量统计**：统计卡 4 列网格（≤1100px 两列、≤640px 单列），图标底色 `#eff4ff`、主色 `#2563eb`，数值 24px tabular-nums。
- **空态**：列表空态沿用 AntD Table Empty；卡片页空态使用虚线边框 `plugento-empty-card`。

### 5.4 列表分页统一要求

- 所有列表接口返回 `PageResult{items,total,page,size}`；所有列表页使用 `PagedTable` 或分页器，禁止一次性加载全量。
- 默认 `page=1,size=10`，`size` 上限 100；前端 `PAGE_SIZE_OPTIONS=[10,20,50]`。
- 搜索/筛选变化回到第 1 页；删除最后一页最后一条后回退页码。

## 6. `plugin-ui` 宿主

`frontend/packages/plugin-ui` 提供 `PluginFrame`：以沙箱 iframe 加载插件 UI（`sandbox="allow-scripts"`），通过 `postMessage` 实现 `plugin-ui/v1` 握手、主题变量下发与事件订阅；校验消息 `source`、`origin` 与协议版本，不向 iframe 暴露宿主 token。

## 7. 可访问性与细节约定

- 所有图片（`AgentIcon`）带空 `alt` 作装饰；按钮均有中文文本或 Tooltip；表单错误就地提示。
- 确认卡、运行中状态、错误提示必须有清晰文本，不仅依赖颜色。
- 长内容（工具参数、审计 JSON、事件 payload）使用等宽字体并单行省略/滚动，抽屉可滚动。
- 空状态使用 `Empty`/`Welcome`；加载态使用 `Spin`/`Skeleton`；危险操作使用 `Popconfirm`。

## 8. 模型路由网关管理端（`@plugento/gateway-admin` 共享包，嵌入 `apps/admin`）

网关管理页面抽到 `frontend/packages/gateway-admin`（只从 `@plugento/ui` 导入组件，白蓝企业风），由 `GatewayClientProvider` 提供 `GatewayClient`（可配置 API 基地址与 Token 获取函数）：

- **嵌入 Plugento 管理端（生产形态）**：`apps/admin` 的「路由网关」菜单渲染 `GatewayAdminPanel`（内部子标签：流转图 / Provider 与 Key / 模型路由 / 客户端 Key / 请求日志），`baseUrl=/api/v1/admin/gateway`、`getToken=() => ''`（同源 Cookie 自动携带）；无独立登录页/Admin Token 输入，SSE 经 Java 后端代理透传；401 时清除登录态回到系统登录页。
- **独立模式（开发/可选）**：`apps/gateway` 使用同一共享包 + 自己的登录壳（Admin Token 存 `localStorage`）与 224px 侧栏；生产 8042 反代只暴露 `/v1/*` 与 `/healthz`，不再对公网开放独立管理页。
- **流转图**：顶部 5 张统计卡（总请求 / 改道 / 活跃请求 / Prompt Tokens / Completion Tokens）；中间 SVG 流转画布展示三列节点：客户端（Plugento Agent / 外部运行底座 / OpenAI 客户端）→ 中央 `plugento-gateway` 节点 → 右侧最多 4 个 Provider 卡片；连接线为贝塞尔路径，请求进行中时客户端到网关、网关到 Provider 的路径以虚线流动 + `<animateMotion>` 光点动画（阶段色：开始浅蓝 / 选路靛蓝 / 流式蓝 / 完成绿 / 失败红），网关节点与当前节点高亮/脉冲；Provider 卡片显示 Key 数量或当前请求的 `生成中·首字` / `耗时·tok/s` / `失败原因`；下方「最近请求是怎么路由的」实时列表（SSE 推送进行中请求 + 最近日志），展示决策链、耗时、首字、速度、tokens、缓存命中与改道次数，点击打开详情抽屉。SSE 通过 `fetch` 读取 `GatewayClient.streamUrl`（带鉴权 header），断线 2.5s 重连，事件完成 9 秒后从动画列表移除。
- **流转图**：顶部 5 张统计卡（总请求 / 改道 / 活跃请求 / Prompt Tokens / Completion Tokens）；中间 SVG 流转画布展示三列节点：客户端（Plugento Agent / 外部运行底座 / OpenAI 客户端）→ 中央 `plugento-gateway` 节点 → 右侧最多 4 个 Provider 卡片；连接线为贝塞尔路径，请求进行中时客户端到网关、网关到 Provider 的路径以虚线流动 + `<animateMotion>` 光点动画（阶段色：开始浅蓝 / 选路靛蓝 / 流式蓝 / 完成绿 / 失败红），网关节点与当前节点高亮/脉冲；Provider 卡片显示 Key 数量或当前请求的 `生成中·首字` / `耗时·tok/s` / `失败原因`；下方「最近请求是怎么路由的」实时列表（SSE 推送进行中请求 + 最近日志），展示决策链、耗时、首字、速度、tokens、缓存命中与改道次数，点击打开详情抽屉。SSE 通过 `fetch` 读取 `/admin/api/stream`（带 Authorization header），断线 2.5s 重连，事件完成 9 秒后从动画列表移除。
- **Provider 与 Key**：每个 Provider 一张白底面板（名称/类型/启停/超时/Base URL + 操作按钮），内嵌 Key 表格（名称、脱敏前缀、权重、启用/冷却状态及 lastError Tooltip、编辑/删除）；Provider 弹窗字段：名称、Base URL、类型（openai / anthropic 预留）、超时秒数、启用；Key 弹窗字段：名称、API Key（编辑时留空保持）、权重、启用。
- **模型路由**：表格展示模型别名、上下文窗口、按优先级排列的路由标签（`P{priority} · Provider → 上游模型`）、启用状态；编辑弹窗含别名、上下文窗口数字输入、启用 Switch 与动态 `Form.List` 路由行（Provider 下拉 / 上游模型 / 优先级 / 权重 / 启用 / 移除 / 添加路由）。
- **客户端 Key**：列表展示名称、Key 前缀、允许模型（空 = 全部模型）、状态、创建时间；签发后顶部蓝底提示只在本次展示一次明文 Key（可复制），编辑不可改明文 Key。
- **请求日志**：状态筛选 + 按模型搜索 + 分页（10/20/50 + 快速跳转）；表格列：时间、客户端、请求模型、路由结果、状态、耗时/首字、Prompt+Completion Tokens 与缓存、改道、查看；详情抽屉 `RequestDetailContent` 展示完整元信息、错误、路由轨迹（每次尝试的 Provider/Key/上游模型/outcome/HTTP 状态/耗时/错误）以及 `ContextBreakdownCard`：已用/上下文窗口大数字与占比、提示词缓存命中率与绿色进度条、按类别着色的上下文分块（系统提示词紫、工具定义青、文件/图片绿、工具结果橙、对话轮次蓝、剩余空间灰色虚线）及各块 token 占比。

## 9. 历史

- 曾实现“玻璃拟态”主题（提交 `f9195788`），实际评审后被否；在 `08bf4117` 整体替换为当前白蓝企业风。[ADR-0003](../adr/ADR-0003-clean-white-blue-enterprise-ui.md)
