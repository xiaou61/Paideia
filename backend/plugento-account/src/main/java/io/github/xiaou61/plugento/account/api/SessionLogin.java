package io.github.xiaou61.plugento.account.api;

/** 登录/会话签发结果，仅 Web 层用于写入 HttpOnly Cookie，不得返回给浏览器响应体。 */
public record SessionLogin(String sessionToken, long expiresInSeconds, UserView user) {}
