package io.github.xiaou61.plugento.account.internal;

import io.github.xiaou61.plugento.account.api.AccountApi;
import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.identity.IdentityProvider;
import org.springframework.stereotype.Component;

/** 默认身份槽位实现：复用本地账号体系的服务端会话校验。 */
@Component
public class LocalIdentityProvider implements IdentityProvider {

    private final AccountApi accountApi;

    public LocalIdentityProvider(AccountApi accountApi) {
        this.accountApi = accountApi;
    }

    @Override
    public Identity authenticate(String sessionToken) {
        AuthenticatedUser user = accountApi.authenticate(sessionToken);
        return new Identity(user.userId(), user.workspaceId(), user.role());
    }
}
