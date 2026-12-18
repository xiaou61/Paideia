package io.github.xiaou61.plugento.kernel.policy;

import io.github.xiaou61.plugento.kernel.api.core.ToolDescriptor;
import io.github.xiaou61.plugento.kernel.api.extension.TrustLevel;
import io.github.xiaou61.plugento.kernel.api.policy.PolicyProvider;
import org.springframework.stereotype.Component;

/** 默认策略：只有 builtin / verified 扩展的只读工具可自动执行，其余全部需要人工确认。 */
@Component
public class TrustAwarePolicyProvider implements PolicyProvider {

    @Override
    public boolean requiresConfirmation(TrustLevel trustLevel, ToolDescriptor descriptor) {
        boolean trusted = trustLevel != null && trustLevel != TrustLevel.COMMUNITY;
        return !(trusted && descriptor != null && descriptor.readOnly());
    }
}
