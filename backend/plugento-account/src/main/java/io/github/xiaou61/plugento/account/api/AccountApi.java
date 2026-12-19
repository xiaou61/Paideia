package io.github.xiaou61.plugento.account.api;

import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;

/** 账号与认证端口（Web 层只依赖这个接口）；浏览器会话使用服务端不透明会话 + HttpOnly Cookie。 */
public interface AccountApi {

    SessionLogin login(String username, String password, String ip, String userAgent);

    void logout(String sessionToken);

    UserView me(AuthenticatedUser principal);

    AuthenticatedUser authenticate(String sessionToken);

    PageResult<UserView> listMembers(long workspaceId, PageQuery query);

    UserView createMember(long workspaceId, String username, String password, String displayName, String role);

    void deleteMember(long workspaceId, long userId);
}
