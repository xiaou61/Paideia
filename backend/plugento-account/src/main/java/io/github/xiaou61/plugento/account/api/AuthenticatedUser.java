package io.github.xiaou61.plugento.account.api;

/** 通过 access JWT 校验后的请求主体。 */
public record AuthenticatedUser(long userId, long workspaceId, String role) {}
