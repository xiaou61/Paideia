package io.github.xiaou61.plugento.kernel.api.channel;

import java.util.Map;

/** 渠道槽位契约：把平台事件投递到具体渠道（Web SSE / 企微 / 钉钉 / 飞书等）。 */
public interface ChannelAdapter {

    String channelType();

    void deliver(String destination, String eventType, Map<String, Object> payload);
}
