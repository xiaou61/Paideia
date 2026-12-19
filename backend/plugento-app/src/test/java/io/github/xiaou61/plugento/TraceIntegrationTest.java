package io.github.xiaou61.plugento;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xiaou61.plugento.kernel.trace.TraceRetentionService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class TraceIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    TraceRetentionService retentionService;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @Test
    @DisplayName("OTLP/HTTP JSON 端点：鉴权、span 映射并异步写入 trace_spans")
    void otlpJsonEndpointIngestsSpan() throws Exception {
        String traceId = UUID.randomUUID().toString().replace("-", "");
        String spanId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String body = """
                {
                  "resourceSpans": [{
                    "resource": {"attributes": [
                      {"key": "plugento.workspace_id", "value": {"intValue": "1"}}
                    ]},
                    "scopeSpans": [{
                      "spans": [{
                        "traceId": "%s",
                        "spanId": "%s",
                        "parentSpanId": "0123456789abcdef",
                        "name": "tool lookup_order",
                        "startTimeUnixNano": "1700000000000000000",
                        "endTimeUnixNano": "1700000001500000000",
                        "attributes": [
                          {"key": "gen_ai.tool.name", "value": {"stringValue": "lookup_order"}},
                          {"key": "gen_ai.request.model", "value": {"stringValue": "stub-model"}},
                          {"key": "gen_ai.usage.input_tokens", "value": {"intValue": "10"}},
                          {"key": "gen_ai.usage.output_tokens", "value": {"intValue": "5"}}
                        ],
                        "status": {"code": 1}
                      }]
                    }]
                  }]
                }
                """.formatted(traceId, spanId);

        HttpResponse<String> unauthorized = postTrace(body, "wrong-key");
        assertThat(unauthorized.statusCode()).isEqualTo(401);

        HttpResponse<String> accepted = postTrace(body, "test-otlp-key");
        assertThat(accepted.statusCode()).isEqualTo(200);

        String status = TraceTestSupport.awaitQuery(jdbcTemplate,
                "SELECT status FROM trace_spans WHERE span_id = ? LIMIT 1", spanId);
        assertThat(status).isEqualTo("SUCCESS");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT type FROM trace_spans WHERE span_id = ?", String.class, spanId))
                .isEqualTo("OTLP_SPAN");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT tool_name FROM trace_spans WHERE span_id = ?", String.class, spanId))
                .isEqualTo("lookup_order");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT model FROM trace_spans WHERE span_id = ?", String.class, spanId))
                .isEqualTo("stub-model");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT prompt_tokens FROM trace_spans WHERE span_id = ?", Integer.class, spanId))
                .isEqualTo(10);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT completion_tokens FROM trace_spans WHERE span_id = ?", Integer.class, spanId))
                .isEqualTo(5);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT attributes_json FROM trace_spans WHERE span_id = ?", String.class, spanId))
                .contains("gen_ai.tool.name");
    }

    @Test
    @DisplayName("保留清理：7 天清理原始明细、30 天删 span、90 天删 run 汇总")
    void retentionCleanupTiers() {
        Instant now = Instant.now();
        Timestamp raw = Timestamp.from(now.minus(8, ChronoUnit.DAYS));
        Timestamp expiredSpan = Timestamp.from(now.minus(31, ChronoUnit.DAYS));
        Timestamp expiredRun = Timestamp.from(now.minus(91, ChronoUnit.DAYS));
        String retainedSpanId = "r" + UUID.randomUUID().toString().replace("-", "").substring(0, 15);
        String expiredSpanId = "x" + UUID.randomUUID().toString().replace("-", "").substring(0, 15);
        String eventId = "evt-" + UUID.randomUUID();
        long expiredRunId = 9_000_000_000L + Math.abs(UUID.randomUUID().getLeastSignificantBits() % 1_000_000);
        String traceId = UUID.randomUUID().toString().replace("-", "");

        jdbcTemplate.update("""
                INSERT INTO trace_spans (workspace_id, run_id, trace_id, span_id, seq, type, name, status,
                    started_at, finished_at, request_summary, response_summary, attributes_json, created_at)
                VALUES (1, 0, ?, ?, 1, 'MANUAL', 'retained', 'SUCCESS', ?, ?, 'raw-request', 'raw-response',
                    '{"a":1}', ?)
                """, traceId, retainedSpanId, raw, raw, raw);
        jdbcTemplate.update("""
                INSERT INTO trace_spans (workspace_id, run_id, trace_id, span_id, seq, type, name, status,
                    started_at, finished_at, created_at)
                VALUES (1, 0, ?, ?, 2, 'MANUAL', 'expired', 'SUCCESS', ?, ?, ?)
                """, traceId, expiredSpanId, expiredSpan, expiredSpan, expiredSpan);
        jdbcTemplate.update("""
                INSERT INTO trace_events (event_id, workspace_id, run_id, trace_id, type, payload_json, created_at)
                VALUES (?, 1, 0, ?, 'MANUAL', '{}', ?)
                """, eventId, traceId, raw);
        jdbcTemplate.update("""
                INSERT INTO trace_runs (workspace_id, run_id, trace_id, status, created_at, updated_at)
                VALUES (1, ?, ?, 'COMPLETED', ?, ?)
                """, expiredRunId, traceId, expiredRun, expiredRun);

        TraceRetentionService.CleanupResult result = retentionService.cleanup();
        assertThat(result.clearedSpanPayloads()).isGreaterThanOrEqualTo(1);
        assertThat(result.deletedEvents()).isGreaterThanOrEqualTo(1);
        assertThat(result.deletedSpans()).isGreaterThanOrEqualTo(1);
        assertThat(result.deletedRuns()).isGreaterThanOrEqualTo(1);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM trace_spans WHERE span_id = ? AND request_summary IS NULL "
                        + "AND response_summary IS NULL AND attributes_json IS NULL", Integer.class, retainedSpanId))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM trace_spans WHERE span_id = ?", Integer.class, expiredSpanId)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM trace_events WHERE event_id = ?", Integer.class, eventId)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM trace_runs WHERE run_id = ?", Integer.class, expiredRunId)).isZero();
    }

    private HttpResponse<String> postTrace(String body, String apiKey) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri("/v1/traces"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .header("x-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }
}
