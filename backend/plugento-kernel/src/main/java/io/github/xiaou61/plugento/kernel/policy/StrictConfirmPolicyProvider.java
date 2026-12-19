package io.github.xiaou61.plugento.kernel.policy;

import io.github.xiaou61.plugento.kernel.api.core.ToolDescriptor;
import io.github.xiaou61.plugento.kernel.api.extension.TrustLevel;
import io.github.xiaou61.plugento.kernel.api.policy.PolicyProvider;

/** 严格策略：所有工具调用（包括只读）都先经过人工确认，适合高审慎场景。 */
public class StrictConfirmPolicyProvider implements PolicyProvider {

    @Override
    public boolean requiresConfirmation(TrustLevel trustLevel, ToolDescriptor descriptor) {
        return true;
    }
}
