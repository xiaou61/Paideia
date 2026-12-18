package io.github.xiaou61.plugento.kernel.api.policy;

import io.github.xiaou61.plugento.kernel.api.core.ToolDescriptor;
import io.github.xiaou61.plugento.kernel.api.extension.TrustLevel;

/** 策略槽位契约：判断一次工具调用是否需要人工确认。 */
public interface PolicyProvider {

    boolean requiresConfirmation(TrustLevel trustLevel, ToolDescriptor descriptor);
}
