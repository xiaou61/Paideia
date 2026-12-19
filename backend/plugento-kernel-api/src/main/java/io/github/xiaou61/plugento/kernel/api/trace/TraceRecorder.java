package io.github.xiaou61.plugento.kernel.api.trace;

import java.time.Instant;

/**
 * Agent 运行追踪采集端口：热路径只调用这里把 span / event / run summary 放入异步队列，
 * 实际落库由后台 Trace Worker 批量完成，不阻塞 Agent 执行。
 */
public interface TraceRecorder {

    record Span(
            long workspaceId,
            Long runId,
            Long sessionId,
            String traceId,
            String spanId,
            String parentSpanId,
            int seq,
            String type,
            String name,
            String status,
            String model,
            String toolName,
            Integer promptTokens,
            Integer completionTokens,
            Instant startedAt,
            Instant finishedAt,
            Long durationMs,
            String errorMessage,
            String requestSummary,
            String responseSummary,
            String attributesJson) {}

    record Event(
            String eventId,
            long workspaceId,
            Long runId,
            String traceId,
            String spanId,
            Integer seq,
            String type,
            String name,
            String status,
            String payloadJson,
            Instant createdAt) {}

    record RunSummary(
            long workspaceId,
            long runId,
            Long sessionId,
            String traceId,
            String status,
            String model,
            Integer promptTokens,
            Integer completionTokens,
            Long durationMs,
            String errorCode,
            String errorMessage,
            Instant startedAt,
            Instant finishedAt,
            Instant createdAt,
            Instant updatedAt) {}

    int nextSeq(long runId);

    void clearSeq(long runId);

    String newSpanId();

    void recordSpan(Span span);

    void recordEvent(Event event);

    void recordRun(RunSummary run);
}
