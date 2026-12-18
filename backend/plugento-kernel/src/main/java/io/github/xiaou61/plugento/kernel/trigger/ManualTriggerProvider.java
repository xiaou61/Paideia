package io.github.xiaou61.plugento.kernel.trigger;

import io.github.xiaou61.plugento.kernel.api.trigger.TriggerProvider;
import org.springframework.stereotype.Component;

/** 默认手工触发：用户在会话里手动发起 Run。 */
@Component
public class ManualTriggerProvider implements TriggerProvider {

    @Override
    public String triggerType() {
        return "manual";
    }

    @Override
    public boolean supports(String eventType) {
        return eventType == null || eventType.isBlank() || "manual".equalsIgnoreCase(eventType)
                || "session.message".equalsIgnoreCase(eventType);
    }
}
