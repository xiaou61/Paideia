package io.github.xiaou61.plugento.kernel.trace;

import io.github.xiaou61.plugento.kernel.api.admin.RunAdminApi.RunStepView;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;

/** 管理端运行步骤查询：优先读取 Trace 库 trace_spans（兼容旧数据由调用方回退 run_steps）。 */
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

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
