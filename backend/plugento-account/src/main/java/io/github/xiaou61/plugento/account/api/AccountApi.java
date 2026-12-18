package io.github.xiaou61.plugento.account.api;

/** 账号与认证端口（Web 层只依赖这个接口）。 */
public interface AccountApi {

    LoginResult login(String username, String password);

    LoginResult refresh(String refreshToken);

    void logout(String refreshToken);

    UserView me(AuthenticatedUser principal);

    AuthenticatedUser authenticate(String accessToken);
}
