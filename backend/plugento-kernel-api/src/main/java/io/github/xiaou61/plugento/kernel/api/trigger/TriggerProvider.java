package io.github.xiaou61.plugento.kernel.api.trigger;

/** 触发方式槽位契约（手工触发 / 定时 / Webhook / 消息事件等）。 */
public interface TriggerProvider {

    String triggerType();

    boolean supports(String eventType);
}
