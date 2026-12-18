package io.github.xiaou61.plugento.account.api;

/** 对外用户视图：不含口令摘要等任何凭据字段。 */
public record UserView(long id, String username, String displayName, String role, long workspaceId) {}
