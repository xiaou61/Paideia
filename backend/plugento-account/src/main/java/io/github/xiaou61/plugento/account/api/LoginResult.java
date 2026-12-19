package io.github.xiaou61.plugento.account.api;

/** 登录响应体：浏览器不接收任何 Token，会话通过 HttpOnly Cookie 下发。 */
public record LoginResult(UserView user, long expiresInSeconds) {}
