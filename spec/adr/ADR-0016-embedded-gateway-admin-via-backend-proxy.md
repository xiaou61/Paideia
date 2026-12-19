# ADR-0016 · 网关管理页无感嵌入 Plugento 管理端（JWT + 后端代理注入内部 Token）

- 状态：Accepted（补充 ADR-0015 的管理端形态；认证方式由 ADR-0017 修订为 HttpOnly Cookie 会话）
- 日期：2026-12-19
- 相关：[api/api.md](../api/api.md)、[frontend/ux.md](../frontend/ux.md)、[architecture/overview.md](../architecture/overview.md)、[operations/security-and-config.md](../operations/security-and-config.md)、[ADR-0015](ADR-0015-model-routing-gateway-mvp.md)

## 背景

ADR-0015 的 MVP 把网关管理 UI 做成了独立 8042 入口 + 独立 Admin Token 登录。用户指出预期是网关嵌入 Plugento 系统，不想要 OAuth 授权流程或第二个登录页，希望「通用无感」。需要把管理页面并入 Plugento 管理端并复用现有登录态，同时保持 Go 网关数据面独立与内部管理 API 安全。

## 决策

1. **前端共享包 `@plugento/gateway-admin`**：把流转图、Provider/Key、模型路由、客户端 Key、请求日志页面抽到 `frontend/packages/gateway-admin`，通过 `GatewayClient`（`baseUrl` + `getToken` + `onUnauthorized`）访问后端，`GatewayClientProvider/useGatewayClient` 注入；`GatewayAdminPanel` 提供内部子标签页。`apps/admin` 在「能力接入」分组下条件显示「路由网关」菜单（`GET /api/v1/capabilities` 含 `model-gateway` 时），渲染 `GatewayAdminPanel`，`baseUrl=/api/v1/admin/gateway`、Token 为管理端现有 JWT；`apps/gateway` 复用同一共享包仅作开发/可选独立入口。
2. **Java 后端无感代理 `GatewayAdminProxyController`**：`/api/v1/admin/gateway/**` 复用现有 `AuthFilter` 的 JWT + `ADMIN` 角色校验（匿名 401、非管理员 403）；对白名单子路径（`overview / stream / providers* / keys/* / models* / client-keys* / requests*`）转发到 `PLUGENTO_GATEWAY_URL` 的 `/admin/api/**`，由后端从配置注入 `PLUGENTO_GATEWAY_ADMIN_TOKEN`（浏览器不接触该 Token）；写方法（POST/PATCH/DELETE）标注 `@AuditAction(action="gateway.config")`；`/stream` 以 `text/event-stream` 逐块 flush 透传 SSE，网关不可达返回 502。不引入 OAuth、SSO 跳转或第二个登录页。
3. **能力清单开关**：`GatewayConfiguration` 仅在 `plugento.gateway.enabled=true`（环境变量 `PLUGENTO_GATEWAY_ENABLED`）时注册 `GatewayProperties` 与 `PlatformModule`（id `model-gateway`，能力 `model-gateway`，管理菜单 `gateway`）；关闭时代理路由不注册（404）、能力清单不含 `model-gateway`、管理端不显示菜单。已有 `AdminApiIntegrationTest` 断言默认关闭，`GatewayAdminProxyIntegrationTest` 覆盖开启后的能力、鉴权、Token 注入、写透传、SSE 透传与未知路径 404。
4. **生产收敛独立入口**：网关 nginx 8042 只反向代理 `/v1/` 与 `/healthz`，根路径与管理 API 返回 404；Go 网关管理 API 仅监听回环地址；管理流量统一走 Plugento 管理端 `/api/`（已关闭代理缓冲，SSE 心跳维持长连接）。Go 网关 `PLUGENTO_GATEWAY_ADMIN_TOKEN` 改为内部服务凭据，与 Plugento 后端配置保持一致。

## 后果

- 正面：用户只登录 Plugento 一次即可管理网关，无 OAuth/二次登录；浏览器永远拿不到网关 Admin Token；网关管理写操作进入统一审计（`gateway.config`）；管理端菜单按能力显隐，与外部运行底座模块机制一致；共享包消除独立管理页与系统管理端之间的代码重复。
- 代价：管理端打包体积增加（共享网关页面进入 admin chunk）；SSE 代理占用一个 Tomcat 请求线程（仅管理员低并发可接受）；网关管理 API 依赖 Plugento 后端在线才能访问（数据面 `/v1` 不依赖）。
- 约束：部署时 Plugento 后端 `PLUGENTO_GATEWAY_URL`/`PLUGENTO_GATEWAY_ADMIN_TOKEN` 与网关本机配置需保持一致；网关管理 API 不要直接暴露公网。

## 备选方案与否决原因

- iframe 嵌入 8042 页面：仍需跨域登录/Token 传递或 OAuth，且样式与 SSE 体验割裂，否决。
- OAuth/OIDC 让网关信任 Plugento：对内部单一管理端过重，增加授权流程与运维成本，否决。
- 完全去掉认证只靠内网：管理 API 若误暴露风险高，且没有管理员身份与审计；保留内部 Token + Plugento JWT 双保险但不增加用户操作，否决无认证。
- 直接把网关页面复制进 admin：与独立入口重复维护，改为共享包复用，否决复制。

## 参考

- `backend/plugento-web/src/main/java/io/github/xiaou61/plugento/web/GatewayAdminProxyController.java`
- `frontend/packages/gateway-admin/`、`frontend/apps/admin/src/App.tsx`
- `.agent/topics/gateway-embedded-admin-flow.svg`
