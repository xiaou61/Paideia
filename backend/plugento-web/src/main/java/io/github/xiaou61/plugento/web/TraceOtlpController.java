package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.UnauthenticatedException;
import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.kernel.api.trace.TraceRecorder;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * 对外 OTLP/HTTP JSON 端点：接收外部 Agent / SDK 上报的 spans，映射为内部 TraceSpan 异步入队。
 * 路径遵循 OTLP 约定 {@code POST /v1/traces}。
 */
@RestController
public class TraceOtlpController {

    private static final Logger log = LoggerFactory.getLogger(TraceOtlpController.class);

    private final TraceRecorder traceRecorder;
    private final String apiKey;
    private final long defaultWorkspaceId;

    public TraceOtlpController(TraceRecorder traceRecorder,
            @Value("${plugento.trace.otlp-api-key:}") String apiKey,
            @Value("${plugento.trace.otlp-default-workspace-id:1}") long defaultWorkspaceId) {
        this.traceRecorder = traceRecorder;
        this.apiKey = apiKey == null ? "" : apiKey;
        this.defaultWorkspaceId = defaultWorkspaceId;
    }

    @PostMapping(value = "/v1/traces", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> traces(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "x-api-key", required = false) String headerKey,
            @RequestBody String body) {
        checkAuth(authorization, headerKey);
        JsonNode root;
        try {
            root = Json.mapper().readTree(body);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("OTLP 请求不是合法 JSON");
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("OTLP 请求体格式不正确");
        }
        int accepted = 0;
        for (JsonNode resourceSpans : array(root.path("resourceSpans"))) {
            Map<String, Object> resourceAttributes = attributes(resourceSpans.path("resource").path("attributes"));
            for (JsonNode scopeSpans : array(resourceSpans.path("scopeSpans"))) {
                for (JsonNode span : array(scopeSpans.path("spans"))) {
                    if (acceptSpan(span, resourceAttributes)) {
                        accepted++;
                    }
                }
            }
        }
        log.debug("OTLP /v1/traces accepted {} spans", accepted);
        return Map.of();
    }

    private void checkAuth(String authorization, String headerKey) {
        if (apiKey.isBlank()) {
            return;
        }
        String bearer = authorization != null && authorization.startsWith("Bearer ")
                ? authorization.substring(7).trim()
                : null;
        if (!apiKey.equals(bearer) && !apiKey.equals(headerKey)) {
            throw new UnauthenticatedException("OTLP API Key 无效");
        }
    }

    private boolean acceptSpan(JsonNode span, Map<String, Object> resourceAttributes) {
        String traceId = text(span, "traceId");
        String spanId = text(span, "spanId");
        if (traceId == null || spanId == null) {
            return false;
        }
        Map<String, Object> attrs = new LinkedHashMap<>(resourceAttributes);
        attrs.putAll(attributes(span.path("attributes")));
        long workspaceId = longAttr(attrs, "plugento.workspace_id", defaultWorkspaceId);
        Long runId = nullableLongAttr(attrs, "plugento.run_id");
        Long sessionId = nullableLongAttr(attrs, "plugento.session_id");
        Instant startedAt = instantNano(span.path("startTimeUnixNano"));
        Instant finishedAt = instantNano(span.path("endTimeUnixNano"));
        if (startedAt == null) {
            startedAt = Instant.now();
        }
        if (finishedAt == null) {
            finishedAt = startedAt;
        }
        long durationMs = Math.max(0, Duration.between(startedAt, finishedAt).toMillis());
        JsonNode statusNode = span.path("status");
        int statusCode = statusNode.path("code").asInt(0);
        String status = switch (statusCode) {
            case 1 -> "SUCCESS";
            case 2 -> "FAILED";
            default -> "UNSET";
        };
        String errorMessage = text(statusNode, "message");
        String name = text(span, "name");
        if (name == null) {
            name = "otlp-span";
        }
        String parentSpanId = text(span, "parentSpanId");
        String toolName = stringAttr(attrs, "gen_ai.tool.name");
        String model = stringAttr(attrs, "gen_ai.request.model");
        Integer promptTokens = intAttr(attrs, "gen_ai.usage.input_tokens", "gen_ai.usage.prompt_tokens");
        Integer completionTokens = intAttr(attrs, "gen_ai.usage.output_tokens", "gen_ai.usage.completion_tokens");
        traceRecorder.recordSpan(new TraceRecorder.Span(
                workspaceId, runId, sessionId, truncate(traceId, 64), truncate(spanId, 32),
                parentSpanId == null ? null : truncate(parentSpanId, 32), 0,
                "OTLP_SPAN", truncate(name, 128), status,
                model == null ? null : truncate(model, 128),
                toolName == null ? null : truncate(toolName, 128),
                promptTokens, completionTokens, startedAt, finishedAt, durationMs,
                errorMessage == null ? null : truncate(errorMessage, 1000),
                null, null, truncate(Json.stringifyOrFallback(attrs, "{}"), 4000)));
        return true;
    }

    private static List<JsonNode> array(JsonNode node) {
        List<JsonNode> out = new ArrayList<>();
        if (node != null && node.isArray()) {
            for (JsonNode item : node) {
                out.add(item);
            }
        }
        return out;
    }

    private static Map<String, Object> attributes(JsonNode arrayNode) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (JsonNode attr : array(arrayNode)) {
            String key = text(attr, "key");
            if (key == null) {
                continue;
            }
            JsonNode value = attr.path("value");
            if (value.has("stringValue")) {
                out.put(key, value.path("stringValue").asText(""));
            } else if (value.has("intValue")) {
                String raw = value.path("intValue").asText("0");
                try {
                    out.put(key, Long.parseLong(raw));
                } catch (NumberFormatException e) {
                    out.put(key, 0L);
                }
            } else if (value.has("doubleValue")) {
                out.put(key, value.path("doubleValue").asDouble(0));
            } else if (value.has("boolValue")) {
                out.put(key, value.path("boolValue").asBoolean(false));
            } else if (value.has("arrayValue")) {
                List<Object> values = new ArrayList<>();
                for (JsonNode item : array(value.path("arrayValue").path("values"))) {
                    values.add(flattenAny(item));
                }
                out.put(key, values);
            } else if (value.has("kvlistValue")) {
                Map<String, Object> map = new LinkedHashMap<>();
                for (JsonNode kv : array(value.path("kvlistValue").path("values"))) {
                    String k = text(kv, "key");
                    if (k != null) {
                        map.put(k, flattenAny(kv.path("value")));
                    }
                }
                out.put(key, map);
            }
        }
        return out;
    }

    private static Object flattenAny(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.has("stringValue")) {
            return value.path("stringValue").asText("");
        }
        if (value.has("intValue")) {
            return value.path("intValue").asText("0");
        }
        if (value.has("doubleValue")) {
            return value.path("doubleValue").asDouble(0);
        }
        if (value.has("boolValue")) {
            return value.path("boolValue").asBoolean(false);
        }
        return value.toString();
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText();
        return text == null || text.isBlank() ? null : text;
    }

    private static String stringAttr(Map<String, Object> attrs, String key) {
        Object value = attrs.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static long longAttr(Map<String, Object> attrs, String key, long defaultValue) {
        Long value = nullableLongAttr(attrs, key);
        return value == null ? defaultValue : value;
    }

    private static Long nullableLongAttr(Map<String, Object> attrs, String key) {
        Object value = attrs.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer intAttr(Map<String, Object> attrs, String... keys) {
        for (String key : keys) {
            Long value = nullableLongAttr(attrs, key);
            if (value != null) {
                return value.intValue();
            }
        }
        return null;
    }

    private static Instant instantNano(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        try {
            String raw = node.asText();
            if (raw == null || raw.isBlank()) {
                return null;
            }
            long nanos = Long.parseLong(raw.trim());
            if (nanos <= 0) {
                return null;
            }
            return Instant.ofEpochSecond(nanos / 1_000_000_000L, nanos % 1_000_000_000L);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
