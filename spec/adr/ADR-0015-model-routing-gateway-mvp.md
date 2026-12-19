# ADR-0015 · 模型路由网关 MVP（独立 Go 服务 + SQLite + 实时流转图）

- 状态：Accepted
- 日期：2026-12-19
- 相关：[architecture/overview.md](../architecture/overview.md)、[architecture/data-model.md](../architecture/data-model.md)、[api/api.md](../api/api.md)、[frontend/ux.md](../frontend/ux.md)、[operations/security-and-config.md](../operations/security-and-config.md)、[ADR-0014](ADR-0014-model-config-context-window-and-routing-plugin.md)

## 背景

用户在讨论「模型配置只加简单上下文窗口、高级模型路由作为插件」后，参考 magpie 提出先做模型路由网关 MVP：OpenAI 兼容转发、Provider/Key/模型路由可配置、失败自动回退、请求与 Token 统计，以及标志性的实时流转图动画。需要确定语言、进程边界、存储、协议范围与配置安全方式。

## 决策

1. **独立 Go 服务，不侵入 Java 内核**：新增 `gateway/` Go 模块（Go 1.26，纯 Go 依赖 `modernc.org/sqlite`），单二进制同时提供数据面 `/v1/*`、控制面 `/admin/api/*` 与内嵌管理 UI（`frontend/apps/gateway` 构建到 `gateway/internal/web/dist` 后 `go:embed`）。Plugento 将模型配置/外部底座 Base URL 指向网关即可；网关也可独立使用。选择 Go 因数据面为 I/O 密集长连接 SSE 转发，goroutine + `net/http` 低开销、单二进制易部署。
2. **MVP 协议**：`GET /v1/models`、`POST /v1/chat/completions`（流式/非流式）、`POST /v1/responses`（供 Codex 使用 Responses API）；SSE 原样透传，不修改响应体；解析 chat 与 responses 的 usage 字段（prompt/input、completion/output、cache hit tokens），上游未返回时用字符级估算兜底。Anthropic `/v1/messages`、嵌入接口放后续。
3. **可配置路由与回退**：SQLite 表 `providers / provider_keys / models / model_routes / client_keys / request_logs`；模型别名可配置多条路由（Provider + 上游模型 + 优先级 + 权重 + 启用）；同 Provider 多 Key 按权重轮询；首字节写出前遇到 401/403/404/408/429/5xx、超时或网络错误时自动切换 Key / 下一条路由；失败 Key 进入内存冷却（401/403 10 分钟、429 按 Retry-After 或 30 秒上限 5 分钟、其他 15 秒），成功清除；非重试 4xx 原样返回客户端；已写出响应后不再重试。
4. **配置热更新与低热路径开销**：配置保存后从 SQLite 重建内存快照并用 `atomic.Pointer` 替换，热路径不查库；请求日志通过带缓冲 channel 异步入队写入 SQLite（满则丢弃，不阻塞响应）；管理端字段校验（Base URL http/https、超时 1~3600s、上下文窗口 1024~10000000）。
5. **安全**：上游 Provider Key 用 `PLUGENTO_GATEWAY_SECRET_KEY` 派生 AES-256-GCM 加密（`enc:v1:`），接口只回显脱敏前缀；客户端虚拟 Key `sk-plg-...` 以 SHA-256 哈希存储、明文只在创建响应返回一次，可配置 `PLUGENTO_GATEWAY_REQUIRE_CLIENT_KEY=true` 强制鉴权与 `allowedModels` 模型白名单；管理 API/UI 使用 `PLUGENTO_GATEWAY_ADMIN_TOKEN` Bearer 鉴权；请求日志默认只存元数据与 token 分块，不存完整 prompt/响应正文。
6. **实时流转图与观测**：网关通过 `/admin/api/stream` SSE 推送 `request.started / route.decided / upstream.first_token / request.completed / request.failed`（环形缓冲最近 80 条 + 15s 心跳）；管理 UI 用 React + SVG + `animateMotion` 绘制客户端 → 网关 → Provider 流转动画、节点高亮/脉冲、状态色（完成绿/失败红/流式蓝/改道橙）与最近请求决策链；`ContextBreakdownCard` 用 5 类上下文分块 + 剩余空间展示上下文窗口占用与提示词缓存命中率。前端使用 `fetch` 流式读取（携带 Authorization header），断线 2.5s 重连，完成事件保留 9 秒后移除。
7. **测试与 CI**：新增 `gateway` CI job 跑 `go test ./...`；Go 测试覆盖上下文 token 估算/分块、假上游 fallback（500→200 + reroutes=1）、非流式/流式 usage 解析、Responses 路径与模型映射、客户端 Key 鉴权与模型白名单、管理员鉴权、日志异步落库；前端 `pnpm -r build` 覆盖 `apps/gateway` 类型检查与构建。

## 后果

- 正面：模型路由网关可独立部署/可选启用，Plugento 内核零改动；Provider/Key/模型路由/客户端 Key 全部可在管理端配置并热生效；实时流转图与请求详情提供直观的路由可观测性；为后续按 Agent/Key 限额、费用统计与路由规则插件打下数据面基础。
- 代价：MVP 为单实例 + SQLite，尚不支持多节点共享配置/日志；上下文分块为估算值（有上游 usage 时实际 tokens 为准）；尚未实现 Anthropic 协议、语义缓存、配额/限流；`gateway/internal/web/dist` 构建产物随仓库提交以支持 Go embed。
- 约束：修改管理端或前端 UI 后需重新 `pnpm --filter @plugento/gateway-ui build` 再编译 Go 二进制；`PLUGENTO_GATEWAY_SECRET_KEY` 与 `PLUGENTO_GATEWAY_ADMIN_TOKEN` 生产必须显式设置且只放服务器本机。

## 备选方案与否决原因

- 用 Java/Spring 实现网关：数据面内存/启动开销高、部署需 JVM；Go 更贴合流式高并发代理，否决 Java。
- 让网关直接读写 Plugento MySQL 业务库：耦合两套应用且网关可独立部署性变差；使用独立 SQLite，后续再按需扩展，否决共享业务库。
- 浏览器端直连模型服务：无法隐藏上游 Key、无法多 Key 池/回退与统一观测，否决。
- 只做纯代理不做 UI/流转图：失去可配置与可观测性，不符合用户参考 magpie 的目标，否决。

## 参考

- `gateway/README.md`、`gateway/internal/gateway/`、`frontend/apps/gateway/`
- `.agent/topics/model-gateway-architecture.svg`
