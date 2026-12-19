package io.github.xiaou61.plugento.kernel.trace;

import java.util.UUID;

/** Trace / Span ID 生成：内部 Run 使用确定性 32 位 hex trace_id，span_id 为 16 位随机 hex。 */
public final class TraceIds {

    private TraceIds() {}

    public static String traceId(long runId) {
        return String.format("%032x", runId);
    }

    public static String spanId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }
}
