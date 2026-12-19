package io.github.xiaou61.plugento.kernel.trace;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Trace 分级保留清理：7 天清理原始明细，30 天清理 span，90 天清理 Run 汇总。 */
@Service
public class TraceRetentionService {

    public record CleanupResult(int clearedSpanPayloads, int deletedEvents, int deletedSpans, int deletedRuns) {}

    private final TraceJdbc traceJdbc;
    private final TraceProperties properties;

    public TraceRetentionService(TraceJdbc traceJdbc, TraceProperties properties) {
        this.traceJdbc = traceJdbc;
        this.properties = properties;
    }

    public CleanupResult cleanup() {
        return cleanup(Instant.now());
    }

    public CleanupResult cleanup(Instant now) {
        if (!traceJdbc.available()) {
            return new CleanupResult(0, 0, 0, 0);
        }
        JdbcTemplate jdbc = traceJdbc.jdbc();
        Timestamp rawCutoff = Timestamp.from(now.minus(properties.getRawRetentionDays(), ChronoUnit.DAYS));
        Timestamp spanCutoff = Timestamp.from(now.minus(properties.getSpanRetentionDays(), ChronoUnit.DAYS));
        Timestamp runCutoff = Timestamp.from(now.minus(properties.getRunRetentionDays(), ChronoUnit.DAYS));
        int cleared = jdbc.update("""
                UPDATE trace_spans SET request_summary = NULL, response_summary = NULL, attributes_json = NULL
                WHERE created_at < ? AND (request_summary IS NOT NULL OR response_summary IS NOT NULL
                    OR attributes_json IS NOT NULL)
                """, rawCutoff);
        int deletedEvents = jdbc.update("DELETE FROM trace_events WHERE created_at < ?", rawCutoff);
        int deletedSpans = jdbc.update("DELETE FROM trace_spans WHERE created_at < ?", spanCutoff);
        int deletedRuns = jdbc.update("DELETE FROM trace_runs WHERE created_at < ?", runCutoff);
        return new CleanupResult(cleared, deletedEvents, deletedSpans, deletedRuns);
    }
}
