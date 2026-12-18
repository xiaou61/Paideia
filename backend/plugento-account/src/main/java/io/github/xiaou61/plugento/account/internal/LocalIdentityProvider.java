package io.github.xiaou61.plugento.account.internal;

import io.github.xiaou61.plugento.account.api.AccountApi;
import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.identity.IdentityProvider;
import org.springframework.stereotype.Component;

/** 默认身份槽位实现：复用本地账号体系的 access JWT 校验。 */
@Component
public class LocalIdentityProvider implements IdentityProvider {

    private final AccountApi accountApi;

    public LocalIdentityProvider(AccountApi accountApi) {
        this.accountApi = accountApi;
    }

    @Override
    public Identity authenticate(String accessToken) {
        AuthenticatedUser user = accountApi.authenticate(accessToken);
        return new Identity(user.userId(), user.workspaceId(), user.role());
    }
}
