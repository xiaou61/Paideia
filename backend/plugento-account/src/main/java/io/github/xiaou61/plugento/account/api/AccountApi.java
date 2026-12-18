package io.github.xiaou61.plugento.account.api;

import java.util.List;

/** 账号与认证端口（Web 层只依赖这个接口）。 */
public interface AccountApi {

    LoginResult login(String username, String password);

    LoginResult refresh(String refreshToken);

    void logout(String refreshToken);

    UserView me(AuthenticatedUser principal);

    AuthenticatedUser authenticate(String accessToken);

    List<UserView> listMembers(long workspaceId);

    UserView createMember(long workspaceId, String username, String password, String displayName, String role);

    void deleteMember(long workspaceId, long userId);
}
