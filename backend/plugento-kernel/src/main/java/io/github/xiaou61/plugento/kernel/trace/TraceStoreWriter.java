package io.github.xiaou61.plugento.kernel.trace;

import io.github.xiaou61.plugento.common.util.Json;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Trace 批量落库：span / event INSERT IGNORE 幂等，run 摘要 UPSERT。 */
@Component
public class TraceStoreWriter {

    private static final Logger log = LoggerFactory.getLogger(TraceStoreWriter.class);
    private static final int MAX_SUMMARY = 8000;
    private static final int MAX_ATTRIBUTES = 4000;
    private static final int MAX_ERROR = 1000;

    private final TraceJdbc traceJdbc;
    private final TraceProperties properties;

    public TraceStoreWriter(TraceJdbc traceJdbc, TraceProperties properties) {
        this.traceJdbc = traceJdbc;
        this.properties = properties;
    }

    public void writeBatch(List<String> envelopes) {
        if (!properties.isEnabled() || !traceJdbc.available() || envelopes == null || envelopes.isEmpty()) {
            return;
        }
        List<JsonNode> spans = new ArrayList<>();
        List<JsonNode> events = new ArrayList<>();
        List<JsonNode> runs = new ArrayList<>();
        for (String envelope : envelopes) {
            try {
                JsonNode root = Json.mapper().readTree(envelope);
                String kind = root.path("kind").asText("");
                JsonNode data = root.path("data");
                switch (kind) {
                    case "span" -> spans.add(data);
                    case "event" -> events.add(data);
                    case "run" -> runs.add(data);
                    default -> log.debug("忽略未知 trace 事件类型：{}", kind);
                }
            } catch (RuntimeException e) {
                log.warn("解析 trace 消息失败：{}", e.getMessage());
            }
        }
        if (!spans.isEmpty()) {
            insertSpans(spans);
        }
        if (!events.isEmpty()) {
            insertEvents(events);
        }
        if (!runs.isEmpty()) {
            upsertRuns(runs);
        }
    }

    private void insertSpans(List<JsonNode> rows) {
        String sql = """
                INSERT IGNORE INTO trace_spans (workspace_id, run_id, session_id, trace_id, span_id, parent_span_id,
                    seq, type, name, status, model, tool_name, prompt_tokens, completion_tokens,
                    started_at, finished_at, duration_ms, error_message, request_summary, response_summary,
                    attributes_json, created_at)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """;
        Timestamp now = Timestamp.from(Instant.now());
        traceJdbc.jdbc().batchUpdate(sql, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int i) throws SQLException {
                JsonNode n = rows.get(i);
                setLong(ps, 1, n.path("workspaceId").asLong(1L));
                setLong(ps, 2, nullableLong(n, "runId"));
                setLong(ps, 3, nullableLong(n, "sessionId"));
                setString(ps, 4, truncate(text(n, "traceId"), 64));
                setString(ps, 5, truncate(text(n, "spanId"), 32));
                setString(ps, 6, truncate(text(n, "parentSpanId"), 32));
                ps.setInt(7, n.path("seq").asInt(0));
                setString(ps, 8, truncate(text(n, "type"), 64));
                setString(ps, 9, truncate(text(n, "name"), 128));
                setString(ps, 10, truncate(text(n, "status"), 32));
                setString(ps, 11, truncate(text(n, "model"), 128));
                setString(ps, 12, truncate(text(n, "toolName"), 128));
                setInt(ps, 13, nullableInt(n, "promptTokens"));
                setInt(ps, 14, nullableInt(n, "completionTokens"));
                setTimestamp(ps, 15, instant(n, "startedAt"));
                setTimestamp(ps, 16, instant(n, "finishedAt"));
                setLong(ps, 17, nullableLong(n, "durationMs"));
                setString(ps, 18, truncate(text(n, "errorMessage"), MAX_ERROR));
                setString(ps, 19, truncate(text(n, "requestSummary"), MAX_SUMMARY));
                setString(ps, 20, truncate(text(n, "responseSummary"), MAX_SUMMARY));
                setString(ps, 21, truncate(text(n, "attributesJson"), MAX_ATTRIBUTES));
                ps.setTimestamp(22, now);
            }

            @Override
            public int getBatchSize() {
                return rows.size();
            }
        });
    }

    private void insertEvents(List<JsonNode> rows) {
        String sql = """
                INSERT IGNORE INTO trace_events (event_id, workspace_id, run_id, trace_id, span_id, seq,
                    type, name, status, payload_json, created_at)
                VALUES (?,?,?,?,?,?,?,?,?,?,?)
                """;
        Timestamp now = Timestamp.from(Instant.now());
        traceJdbc.jdbc().batchUpdate(sql, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int i) throws SQLException {
                JsonNode n = rows.get(i);
                setString(ps, 1, truncate(text(n, "eventId"), 64));
                setLong(ps, 2, n.path("workspaceId").asLong(1L));
                setLong(ps, 3, nullableLong(n, "runId"));
                setString(ps, 4, truncate(text(n, "traceId"), 64));
                setString(ps, 5, truncate(text(n, "spanId"), 32));
                setInt(ps, 6, nullableInt(n, "seq"));
                setString(ps, 7, truncate(text(n, "type"), 64));
                setString(ps, 8, truncate(text(n, "name"), 128));
                setString(ps, 9, truncate(text(n, "status"), 32));
                setString(ps, 10, truncate(text(n, "payloadJson"), MAX_SUMMARY));
                Instant createdAt = instant(n, "createdAt");
                ps.setTimestamp(11, createdAt == null ? now : Timestamp.from(createdAt));
            }

            @Override
            public int getBatchSize() {
                return rows.size();
            }
        });
    }

    private void upsertRuns(List<JsonNode> rows) {
        String sql = """
                INSERT INTO trace_runs (workspace_id, run_id, session_id, trace_id, status, model,
                    prompt_tokens, completion_tokens, duration_ms, error_code, error_message,
                    started_at, finished_at, created_at, updated_at)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                ON DUPLICATE KEY UPDATE
                    status = VALUES(status),
                    model = COALESCE(VALUES(model), model),
                    prompt_tokens = COALESCE(VALUES(prompt_tokens), prompt_tokens),
                    completion_tokens = COALESCE(VALUES(completion_tokens), completion_tokens),
                    duration_ms = COALESCE(VALUES(duration_ms), duration_ms),
                    error_code = VALUES(error_code),
                    error_message = VALUES(error_message),
                    started_at = COALESCE(started_at, VALUES(started_at)),
                    finished_at = COALESCE(VALUES(finished_at), finished_at),
                    updated_at = VALUES(updated_at)
                """;
        Timestamp now = Timestamp.from(Instant.now());
        traceJdbc.jdbc().batchUpdate(sql, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int i) throws SQLException {
                JsonNode n = rows.get(i);
                setLong(ps, 1, n.path("workspaceId").asLong(1L));
                setLong(ps, 2, n.path("runId").asLong(0L));
                setLong(ps, 3, nullableLong(n, "sessionId"));
                setString(ps, 4, truncate(text(n, "traceId"), 64));
                setString(ps, 5, truncate(text(n, "status"), 32));
                setString(ps, 6, truncate(text(n, "model"), 128));
                setInt(ps, 7, nullableInt(n, "promptTokens"));
                setInt(ps, 8, nullableInt(n, "completionTokens"));
                setLong(ps, 9, nullableLong(n, "durationMs"));
                setString(ps, 10, truncate(text(n, "errorCode"), 64));
                setString(ps, 11, truncate(text(n, "errorMessage"), MAX_ERROR));
                setTimestamp(ps, 12, instant(n, "startedAt"));
                setTimestamp(ps, 13, instant(n, "finishedAt"));
                Instant createdAt = instant(n, "createdAt");
                Instant updatedAt = instant(n, "updatedAt");
                ps.setTimestamp(14, createdAt == null ? now : Timestamp.from(createdAt));
                ps.setTimestamp(15, updatedAt == null ? now : Timestamp.from(updatedAt));
            }

            @Override
            public int getBatchSize() {
                return rows.size();
            }
        });
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        return value.isTextual() ? value.asText() : value.toString();
    }

    private static Long nullableLong(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asLong();
    }

    private static Integer nullableInt(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asInt();
    }

    private static Instant instant(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        long millis = value.asLong();
        return millis <= 0 ? null : Instant.ofEpochMilli(millis);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static void setString(PreparedStatement ps, int idx, String value) throws SQLException {
        if (value == null) {
            ps.setNull(idx, Types.VARCHAR);
        } else {
            ps.setString(idx, value);
        }
    }

    private static void setLong(PreparedStatement ps, int idx, Long value) throws SQLException {
        if (value == null) {
            ps.setNull(idx, Types.BIGINT);
        } else {
            ps.setLong(idx, value);
        }
    }

    private static void setInt(PreparedStatement ps, int idx, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(idx, Types.INTEGER);
        } else {
            ps.setInt(idx, value);
        }
    }

    private static void setTimestamp(PreparedStatement ps, int idx, Instant value) throws SQLException {
        if (value == null) {
            ps.setNull(idx, Types.TIMESTAMP);
        } else {
            ps.setTimestamp(idx, Timestamp.from(value));
        }
    }
}
