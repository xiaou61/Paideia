package io.github.xiaou61.plugento.kernel.trace;

import io.github.xiaou61.plugento.kernel.api.admin.RunAdminApi.RunStepView;
import io.github.xiaou61.plugento.kernel.api.admin.RunAdminApi.TraceEventView;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;

/** 管理端运行追踪查询：读取 Trace 库 trace_spans / trace_events / trace_runs。 */
@Service
public class TraceQueryService {

    private final TraceJdbc traceJdbc;

    public TraceQueryService(TraceJdbc traceJdbc) {
        this.traceJdbc = traceJdbc;
    }

    public List<RunStepView> listSpans(long runId) {
        if (!traceJdbc.available()) {
            return List.of();
        }
        return traceJdbc.jdbc().query("""
                SELECT id, seq, type, tool_name, request_summary, response_summary, status, error_message,
                       started_at, finished_at
                FROM trace_spans WHERE run_id = ? ORDER BY seq ASC, id ASC
                """, (rs, rowNum) -> new RunStepView(
                rs.getLong("id"),
                rs.getInt("seq"),
                rs.getString("type"),
                rs.getString("tool_name"),
                rs.getString("request_summary"),
                rs.getString("response_summary"),
                rs.getString("status"),
                rs.getString("error_message"),
                toInstant(rs.getTimestamp("started_at")),
                toInstant(rs.getTimestamp("finished_at"))), runId);
    }

    public List<TraceEventView> listEvents(long runId) {
        if (!traceJdbc.available()) {
            return List.of();
        }
        return traceJdbc.jdbc().query("""
                SELECT id, event_id, run_id, trace_id, span_id, seq, type, name, status, payload_json, created_at
                FROM trace_events WHERE run_id = ? ORDER BY id ASC
                """, (rs, rowNum) -> new TraceEventView(
                rs.getLong("id"),
                rs.getString("event_id"),
                (Long) rs.getObject("run_id", Long.class),
                rs.getString("trace_id"),
                rs.getString("span_id"),
                (Integer) rs.getObject("seq", Integer.class),
                rs.getString("type"),
                rs.getString("name"),
                rs.getString("status"),
                rs.getString("payload_json"),
                toInstant(rs.getTimestamp("created_at"))), runId);
    }

    public String findTraceId(long runId) {
        if (traceJdbc.available()) {
            List<String> rows = traceJdbc.jdbc().query(
                    "SELECT trace_id FROM trace_runs WHERE run_id = ? LIMIT 1",
                    (rs, rowNum) -> rs.getString("trace_id"), runId);
            if (!rows.isEmpty() && rows.get(0) != null) {
                return rows.get(0);
            }
        }
        return TraceIds.traceId(runId);
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
