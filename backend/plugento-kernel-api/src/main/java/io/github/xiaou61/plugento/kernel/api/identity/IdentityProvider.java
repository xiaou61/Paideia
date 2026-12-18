package io.github.xiaou61.plugento.kernel.api.identity;

/** 身份槽位契约：替换本地账号体系时，由其他实现完成 access token 校验。 */
public interface IdentityProvider {

    record Identity(long userId, long workspaceId, String role) {}

    Identity authenticate(String accessToken);
}
