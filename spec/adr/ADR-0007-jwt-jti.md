# ADR-0007 · JWT 增加随机 jti

- 状态：Superseded by ADR-0017（JWT 已替换为服务端不透明会话 + HttpOnly Cookie）
- 日期：2026-12-19
- 相关：[operations/security-and-config.md](../operations/security-and-config.md)、[operations/testing-and-delivery.md](../operations/testing-and-delivery.md)

## 背景

CI 中 `ChatFlowIntegrationTest` 失败：测试断言刷新后的 access token 与旧 token 不同，但两次签发发生在同一秒内，JWT payload（sub/iat/exp 等）完全一致，HMAC 签名也一致，导致新旧 token 字符串相同。

## 决策

`JwtTokenService` 签发 access token 时加入随机 `jti`（`UUID.randomUUID().toString()`），保证每次签发的 token 唯一。

## 后果

- 正面：同秒刷新得到不同 token；后续若需要基于 jti 的吊销/黑名单也有基础字段；CI 稳定。
- 代价：每次签发多 16 字节左右载荷；jti 目前不落库、不做吊销检查。
- 约束：测试不再依赖时间推进来区分 token；若未来实现 token 吊销，需要新增存储或黑名单。

## 备选方案与否决原因

- 在测试中 `sleep` 跨秒：不稳定且掩盖真实问题，否决。
- 降低 `iat` 精度到秒以下：JWT 时间声明为秒级，非标准，否决。

## 参考

- `backend/plugento-account/src/main/java/io/github/xiaou61/plugento/account/internal/JwtTokenService.java`
- 提交 `fe6ace7b`
