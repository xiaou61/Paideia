package io.github.xiaou61.plugento.kernel.telemetry;

import io.github.xiaou61.plugento.kernel.api.telemetry.TelemetryExporter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 默认遥测导出：结构化日志 + 内存事件计数，后续可替换为 Micrometer / OTel 实现。 */
@Component
public class LoggingTelemetryExporter implements TelemetryExporter {

    private static final Logger log = LoggerFactory.getLogger("plugento.telemetry");

    private final Map<String, AtomicLong> counters = new ConcurrentHashMap<>();

    @Override
    public void record(String event, Map<String, Object> attributes) {
        String key = event == null || event.isBlank() ? "unknown" : event;
        long count = counters.computeIfAbsent(key, ignored -> new AtomicLong()).incrementAndGet();
        log.info("telemetry event={} count={} attributes={}", key, count, attributes == null ? Map.of() : attributes);
    }

    public long count(String event) {
        AtomicLong counter = counters.get(event);
        return counter == null ? 0 : counter.get();
    }
}
