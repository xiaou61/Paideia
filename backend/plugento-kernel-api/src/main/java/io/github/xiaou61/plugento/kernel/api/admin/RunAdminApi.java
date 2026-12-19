package io.github.xiaou61.plugento.kernel.api.admin;

import io.github.xiaou61.plugento.kernel.api.admin.AuditLogApi.AuditLogView;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.time.Instant;
import java.util.List;

public interface RunAdminApi {

    record RunAdminView(long id, long sessionId, String status, Integer promptTokens,
            Integer completionTokens, String errorCode, String errorMessage,
            Instant startedAt, Instant finishedAt) {}

    record RunStepView(long id, int seq, String type, String toolName, String requestJson,
            String responseJson, String status, String errorMessage, Instant startedAt, Instant finishedAt) {}

    record TraceEventView(long id, String eventId, Long runId, String traceId, String spanId, Integer seq,
            String type, String name, String status, String payloadJson, Instant createdAt) {}

    record RunTraceView(String traceId, RunAdminView run, List<RunStepView> steps,
            List<TraceEventView> events, List<AuditLogView> auditLogs) {}

    PageResult<RunAdminView> list(long workspaceId, String status, Long sessionId, PageQuery query);

    List<RunStepView> steps(long workspaceId, long runId);

    RunTraceView trace(long workspaceId, long runId);
}
