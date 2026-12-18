package io.github.xiaou61.plugento.account.api;

import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;

/** 账号与认证端口（Web 层只依赖这个接口）。 */
public interface AccountApi {

    LoginResult login(String username, String password);

    LoginResult refresh(String refreshToken);

    void logout(String refreshToken);

    UserView me(AuthenticatedUser principal);

    AuthenticatedUser authenticate(String accessToken);

    PageResult<UserView> listMembers(long workspaceId, PageQuery query);

    UserView createMember(long workspaceId, String username, String password, String displayName, String role);

    void deleteMember(long workspaceId, long userId);
}
