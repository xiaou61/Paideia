package io.github.xiaou61.plugento.kernel.trace;

import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.kernel.api.trace.TraceRecorder;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** TraceRecorder 默认实现：只做轻量 JSON 组装 + 异步入队，队列满时计数丢弃不阻塞主流程。 */
@Component
public class TraceRecorderImpl implements TraceRecorder {

    private static final Logger log = LoggerFactory.getLogger(TraceRecorderImpl.class);

    private final TraceTransport transport;
    private final TraceProperties properties;
    private final Map<Long, AtomicInteger> seqByRun = new ConcurrentHashMap<>();
    private final AtomicLong enqueued = new AtomicLong();
    private final AtomicLong dropped = new AtomicLong();
    private final AtomicLong sampledOut = new AtomicLong();

    public TraceRecorderImpl(TraceTransport transport, TraceProperties properties) {
        this.transport = transport;
        this.properties = properties;
    }

    @Override
    public int nextSeq(long runId) {
        return seqByRun.computeIfAbsent(runId, ignored -> new AtomicInteger()).incrementAndGet();
    }

    @Override
    public void clearSeq(long runId) {
        seqByRun.remove(runId);
    }

    @Override
    public String newSpanId() {
        return TraceIds.spanId();
    }

    @Override
    public void recordSpan(Span span) {
        if (span == null) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("workspaceId", span.workspaceId());
        data.put("runId", span.runId());
        data.put("sessionId", span.sessionId());
        data.put("traceId", span.traceId());
        data.put("spanId", span.spanId());
        data.put("parentSpanId", span.parentSpanId());
        data.put("seq", span.seq());
        data.put("type", span.type());
        data.put("name", span.name());
        data.put("status", span.status());
        data.put("model", span.model());
        data.put("toolName", span.toolName());
        data.put("promptTokens", span.promptTokens());
        data.put("completionTokens", span.completionTokens());
        data.put("startedAt", millis(span.startedAt()));
        data.put("finishedAt", millis(span.finishedAt()));
        data.put("durationMs", span.durationMs());
        data.put("errorMessage", span.errorMessage());
        data.put("requestSummary", span.requestSummary());
        data.put("responseSummary", span.responseSummary());
        data.put("attributesJson", span.attributesJson());
        publish("span", data);
    }

    @Override
    public void recordEvent(Event event) {
        if (event == null) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("eventId", event.eventId());
        data.put("workspaceId", event.workspaceId());
        data.put("runId", event.runId());
        data.put("traceId", event.traceId());
        data.put("spanId", event.spanId());
        data.put("seq", event.seq());
        data.put("type", event.type());
        data.put("name", event.name());
        data.put("status", event.status());
        data.put("payloadJson", event.payloadJson());
        data.put("createdAt", millis(event.createdAt()));
        publish("event", data);
    }

    @Override
    public void recordRun(RunSummary run) {
        if (run == null) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("workspaceId", run.workspaceId());
        data.put("runId", run.runId());
        data.put("sessionId", run.sessionId());
        data.put("traceId", run.traceId());
        data.put("status", run.status());
        data.put("model", run.model());
        data.put("promptTokens", run.promptTokens());
        data.put("completionTokens", run.completionTokens());
        data.put("durationMs", run.durationMs());
        data.put("errorCode", run.errorCode());
        data.put("errorMessage", run.errorMessage());
        data.put("startedAt", millis(run.startedAt()));
        data.put("finishedAt", millis(run.finishedAt()));
        data.put("createdAt", millis(run.createdAt()));
        data.put("updatedAt", millis(run.updatedAt()));
        publish("run", data);
    }

    private void publish(String kind, Map<String, Object> data) {
        if (!properties.isEnabled()) {
            return;
        }
        if (!shouldKeep(kind, data)) {
            sampledOut.incrementAndGet();
            return;
        }
        try {
            Map<String, Object> envelope = new LinkedHashMap<>();
            envelope.put("kind", kind);
            envelope.put("data", data);
            if (transport.publish(Json.stringify(envelope))) {
                enqueued.incrementAndGet();
            } else {
                dropped.incrementAndGet();
            }
        } catch (RuntimeException e) {
            dropped.incrementAndGet();
            log.warn("trace 事件入队失败：{}", e.getMessage());
        }
    }

    public long enqueuedCount() {
        return enqueued.get();
    }

    public long droppedCount() {
        return dropped.get();
    }

    public long sampledOutCount() {
        return sampledOut.get();
    }

    /**
     * 分级采样：Run 摘要、关键事件（run/confirmation/error）与非成功 span 永远保留；
     * 健康流量明细按 trace_id 哈希做确定性 Head 采样，保证同一 trace 的采样结果一致。
     */
    private boolean shouldKeep(String kind, Map<String, Object> data) {
        if (!properties.isSamplingEnabled() || properties.getSamplingRate() >= 1.0) {
            return true;
        }
        if ("run".equals(kind)) {
            return true;
        }
        if ("event".equals(kind)) {
            String type = String.valueOf(data.getOrDefault("type", ""));
            if (type.startsWith("run.") || type.startsWith("confirmation.") || "error".equals(type)) {
                return true;
            }
            return traceSampled(data);
        }
        if ("span".equals(kind)) {
            String status = String.valueOf(data.getOrDefault("status", ""));
            if (!"SUCCESS".equals(status)) {
                return true;
            }
            return traceSampled(data);
        }
        return true;
    }

    private boolean traceSampled(Map<String, Object> data) {
        double rate = properties.getSamplingRate();
        if (rate <= 0.0) {
            return false;
        }
        Object traceId = data.get("traceId");
        if (traceId == null) {
            return false;
        }
        int bucket = Math.floorMod(traceId.toString().hashCode(), 10_000);
        return bucket < (int) Math.round(rate * 10_000);
    }

    private static Long millis(Instant instant) {
        return instant == null ? null : instant.toEpochMilli();
    }
}
