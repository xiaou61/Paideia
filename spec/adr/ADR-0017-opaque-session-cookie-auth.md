# ADR-0017 · 服务端不透明会话 + HttpOnly Cookie 认证（取代 JWT localStorage）

- 状态：Accepted（取代 ADR-0007；修订 ADR-0016 的认证方式：JWT → Cookie 会话）
- 日期：2026-12-19
- 相关：[api/api.md](../api/api.md)、[architecture/data-model.md](../architecture/data-model.md)、[operations/security-and-config.md](../operations/security-and-config.md)、[frontend/ux.md](../frontend/ux.md)、[ADR-0007](ADR-0007-jwt-jti.md)

## 背景

原认证为 HS256 access JWT 存 `localStorage`（15m）+ 后端 refresh token 哈希链（14d），但前端从未保存/使用 refresh token，也没有调用 `/auth/refresh`；退出登录只发送 `{}` 导致 refresh 链未被吊销；access JWT 无状态无法即时吊销，角色/成员变更最多 15 分钟不生效；XSS 可直接从 `localStorage` 窃取 Bearer Token；SSE/下载需手写 Authorization 头。用户提出 JWT 不够安全，希望换成无感且更安全的方案（不要 OAuth、不要二次登录）。

## 决策

1. **服务端不透明会话 + HttpOnly Cookie**：新增迁移 `V20261219250000__auth_sessions.sql` 建立 `auth_sessions`（id、user_id、workspace_id、token_hash 唯一、created_at、last_seen_at、expires_at、revoked_at、ip、user_agent）。登录生成 32 字节随机令牌，数据库只存 SHA-256 哈希；通过 `Set-Cookie: plugento_session=<token>; Path=/; HttpOnly; SameSite=Lax; Max-Age=<sessionMaxTtl>` 下发（`PLUGENTO_AUTH_COOKIE_SECURE=true` 时加 `Secure`）。响应体不再返回 `accessToken`/`refreshToken`，`LoginResult{user, expiresInSeconds}`；`/api/v1/auth/refresh` 移除，旧 `refresh_tokens` 表保留但不再读写。
2. **校验与生命周期**：`AuthFilter` 从 Cookie（兼容 Bearer 同一不透明会话令牌）取令牌交给 `AccountApi.authenticate`；`LocalAccountService` 按哈希查会话，校验 `revoked_at`、绝对过期 `expires_at`（`session-max-ttl` 默认 7d）与滑动空闲超时 `last_seen_at + session-idle-ttl`（默认 12h，超时写 `revoked_at` 并 401）；每次请求实时加载 `users.status` 与 `memberships` 角色（权限变更立即生效）；活跃时每 60s 节流更新 `last_seen_at`。登出吊销当前会话并清 Cookie（`Max-Age=0`）；删除成员时 `revokeByUser` 吊销其全部会话。
3. **CSRF 防护**：依赖 Cookie `SameSite=Lax` + `AuthFilter` 对非 GET/HEAD/OPTIONS 的 `/api/v1/**` 校验：`Sec-Fetch-Site` 只允许 `same-origin`/`none`；若有 `Origin`/`Referer` 则其 authority 必须匹配请求 `Host`/`X-Forwarded-Host`，或命中 `plugento.web.allowed-origins`（仅开发源）；不满足返回 403「跨站请求被拒绝」。保持同源部署 nginx 反代，不放开跨域 Cookie。
4. **前端无 Token 化**：`@plugento/core` 移除 `TOKEN_KEY/getToken/setToken/clearToken`；`apiRequest/uploadForm/streamSse` 使用 `credentials: 'same-origin'` 自动携带 Cookie（保留 `_token` 占位参数以最小化调用点改动）；工作台/管理端启动先调用 `/api/v1/auth/me` 恢复会话（刷新页面不再掉登录），登录只保存用户信息，退出调用 `/auth/logout` 并清空状态；启动时清理旧版 `localStorage` 的 `plugento.accessToken`。下载与 SSE 自动携带 Cookie；网关嵌入客户端 `GatewayClient` 同样 `credentials: 'same-origin'`，嵌入管理端不再传递 Token（`getToken: () => ''`）。
5. **配置与测试**：`plugento.auth` 改为 `cookie-name`、`cookie-secure`、`session-idle-ttl`、`session-max-ttl`（`PLUGENTO_AUTH_COOKIE_NAME/COOKIE_SECURE/SESSION_IDLE_TTL/SESSION_MAX_TTL`），移除 `PLUGENTO_AUTH_SECRET`；集成测试登录 helper 改为提取 `Set-Cookie` 并发送 `Cookie` 头；`ChatFlowIntegrationTest` 改为验证退出吊销、跨站 403 与旧 refresh 不可用；新增 `SessionAuthIntegrationTest` 验证 Cookie 属性、哈希落库与空闲超时吊销。

## 后果

- 正面：浏览器 JS 无法读取会话令牌，XSS 窃取不到持久凭据；退出/删成员/角色变更即时生效；刷新页面保持登录且空闲 12h/最长 7d 自动过期；所有同源请求与 SSE/下载自动带 Cookie，无需维护 Bearer 头与刷新逻辑；网关嵌入代理继续复用同一会话与 ADMIN 校验。
- 代价：每次认证多一次 `auth_sessions` 查询（活跃会话每 60s 一次轻量更新）；引入 CSRF 面需同源校验（已覆盖）；当前线上为 HTTP，`Secure` 属性需启用 HTTPS 后开启（`HttpOnly` + `SameSite=Lax` 在 HTTP 下仍有效，但明文传输问题与其他凭据一致）；旧登录态升级后需重新登录一次。
- 约束：管理写请求必须经同源浏览器/代理（跨站 Origin 会被 403）；未来给 CLI/外部程序提供 API Token 时应单独签发可吊销的不透明 Token，不复用浏览器 Cookie。

## 备选方案与否决原因

- 保留 JWT 并把 refresh 放 HttpOnly Cookie：仍需维护刷新轮换与 access 不可吊销窗口，复杂度高于不透明会话；本项目为自有同源 SPA，无跨服务无状态验签需求，否决。
- PASETO/JWE 替换 JWT：仍为 Bearer 令牌，无法解决 `localStorage` 窃取与即时吊销，否决。
- OAuth2/OIDC 外部 IdP：对自托管单管理端过重，引入额外身份服务与授权流程，否决（未来企业 SSO 可再接入）。
- 完全无认证仅靠内网：管理权限与审计缺失，否决。

## 参考

- `backend/plugento-account/src/main/java/io/github/xiaou61/plugento/account/internal/LocalAccountService.java`
- `backend/plugento-web/src/main/java/io/github/xiaou61/plugento/web/AuthFilter.java`、`AuthController.java`
- `backend/plugento-app/src/main/resources/db/migration/V20261219250000__auth_sessions.sql`
- `.agent/topics/auth-session-cookie-flow.svg`
