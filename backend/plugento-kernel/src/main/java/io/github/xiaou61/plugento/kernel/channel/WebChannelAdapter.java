package io.github.xiaou61.plugento.kernel.channel;

import io.github.xiaou61.plugento.kernel.api.channel.ChannelAdapter;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 默认 Web 渠道：当前工作台通过 SSE 直接订阅 RunEventHub，这里提供统一渠道投递入口。 */
@Component
public class WebChannelAdapter implements ChannelAdapter {

    private static final Logger log = LoggerFactory.getLogger(WebChannelAdapter.class);

    @Override
    public String channelType() {
        return "web";
    }

    @Override
    public void deliver(String destination, String eventType, Map<String, Object> payload) {
        log.debug("web channel event destination={} event={} payload={}", destination, eventType, payload);
    }
}
