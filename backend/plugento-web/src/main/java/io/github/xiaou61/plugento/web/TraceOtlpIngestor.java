package io.github.xiaou61.plugento.web;

import com.google.protobuf.ByteString;
import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.kernel.api.trace.TraceRecorder;
import io.opentelemetry.proto.collector.trace.v1.ExportTraceServiceRequest;
import io.opentelemetry.proto.common.v1.AnyValue;
import io.opentelemetry.proto.common.v1.KeyValue;
import io.opentelemetry.proto.trace.v1.ResourceSpans;
import io.opentelemetry.proto.trace.v1.ScopeSpans;
import io.opentelemetry.proto.trace.v1.Span;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** OTLP span 映射：JSON 与 Protobuf 共用同一套内部 TraceRecorder.Span 模型。 */
@Component
public class TraceOtlpIngestor {

    private final TraceRecorder traceRecorder;
    private final long defaultWorkspaceId;

    public TraceOtlpIngestor(TraceRecorder traceRecorder,
            @Value("${plugento.trace.otlp-default-workspace-id:1}") long defaultWorkspaceId) {
        this.traceRecorder = traceRecorder;
        this.defaultWorkspaceId = defaultWorkspaceId;
    }

    public int ingestJson(JsonNode root) {
        int accepted = 0;
        for (JsonNode resourceSpans : array(root.path("resourceSpans"))) {
            Map<String, Object> resourceAttributes = jsonAttributes(resourceSpans.path("resource").path("attributes"));
            for (JsonNode scopeSpans : array(resourceSpans.path("scopeSpans"))) {
                for (JsonNode span : array(scopeSpans.path("spans"))) {
                    if (acceptJsonSpan(span, resourceAttributes)) {
                        accepted++;
                    }
                }
            }
        }
        return accepted;
    }

    public int ingestProtobuf(ExportTraceServiceRequest request) {
        int accepted = 0;
        for (ResourceSpans resourceSpans : request.getResourceSpansList()) {
            Map<String, Object> resourceAttributes = protoAttributes(
                    resourceSpans.getResource().getAttributesList());
            for (ScopeSpans scopeSpans : resourceSpans.getScopeSpansList()) {
                for (Span span : scopeSpans.getSpansList()) {
                    if (acceptProtoSpan(span, resourceAttributes)) {
                        accepted++;
                    }
                }
            }
        }
        return accepted;
    }

    private boolean acceptJsonSpan(JsonNode span, Map<String, Object> resourceAttributes) {
        String traceId = text(span, "traceId");
        String spanId = text(span, "spanId");
        if (traceId == null || spanId == null) {
            return false;
        }
        Map<String, Object> attrs = new LinkedHashMap<>(resourceAttributes);
        attrs.putAll(jsonAttributes(span.path("attributes")));
        Instant startedAt = instantNano(span.path("startTimeUnixNano"));
        Instant finishedAt = instantNano(span.path("endTimeUnixNano"));
        JsonNode statusNode = span.path("status");
        String status = statusFromCode(statusNode.path("code").asInt(0));
        String name = text(span, "name");
        String parentSpanId = text(span, "parentSpanId");
        emit(attrs, traceId, spanId, parentSpanId, name, status, text(statusNode, "message"),
                startedAt, finishedAt);
        return true;
    }

    private boolean acceptProtoSpan(Span span, Map<String, Object> resourceAttributes) {
        String traceId = hex(span.getTraceId());
        String spanId = hex(span.getSpanId());
        if (traceId.isEmpty() || spanId.isEmpty()) {
            return false;
        }
        Map<String, Object> attrs = new LinkedHashMap<>(resourceAttributes);
        attrs.putAll(protoAttributes(span.getAttributesList()));
        String parentSpanId = span.getParentSpanId().isEmpty() ? null : hex(span.getParentSpanId());
        String status = statusFromCode(span.getStatus().getCodeValue());
        emit(attrs, traceId, spanId, parentSpanId, span.getName(), status,
                span.getStatus().getMessage(), protoInstant(span.getStartTimeUnixNano()),
                protoInstant(span.getEndTimeUnixNano()));
        return true;
    }

    private void emit(Map<String, Object> attrs, String traceId, String spanId, String parentSpanId,
            String name, String status, String errorMessage, Instant rawStart, Instant rawEnd) {
        Instant startedAt = rawStart == null ? Instant.now() : rawStart;
        Instant finishedAt = rawEnd == null ? startedAt : rawEnd;
        long durationMs = Math.max(0, Duration.between(startedAt, finishedAt).toMillis());
        long workspaceId = longAttr(attrs, "plugento.workspace_id", defaultWorkspaceId);
        Long runId = nullableLongAttr(attrs, "plugento.run_id");
        Long sessionId = nullableLongAttr(attrs, "plugento.session_id");
        String toolName = stringAttr(attrs, "gen_ai.tool.name");
        String model = stringAttr(attrs, "gen_ai.request.model");
        Integer promptTokens = intAttr(attrs, "gen_ai.usage.input_tokens", "gen_ai.usage.prompt_tokens");
        Integer completionTokens = intAttr(attrs, "gen_ai.usage.output_tokens", "gen_ai.usage.completion_tokens");
        traceRecorder.recordSpan(new TraceRecorder.Span(
                workspaceId, runId, sessionId, truncate(traceId, 64), truncate(spanId, 32),
                parentSpanId == null ? null : truncate(parentSpanId, 32), 0,
                "OTLP_SPAN", truncate(name == null || name.isBlank() ? "otlp-span" : name, 128),
                status, model == null ? null : truncate(model, 128),
                toolName == null ? null : truncate(toolName, 128),
                promptTokens, completionTokens, startedAt, finishedAt, durationMs,
                errorMessage == null || errorMessage.isBlank() ? null : truncate(errorMessage, 1000),
                null, null, truncate(Json.stringifyOrFallback(attrs, "{}"), 4000)));
    }

    private static String statusFromCode(int code) {
        return switch (code) {
            case 1 -> "SUCCESS";
            case 2 -> "FAILED";
            default -> "UNSET";
        };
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

    private static Map<String, Object> jsonAttributes(JsonNode arrayNode) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (JsonNode attr : array(arrayNode)) {
            String key = text(attr, "key");
            if (key != null) {
                out.put(key, jsonAnyValue(attr.path("value")));
            }
        }
        return out;
    }

    private static Object jsonAnyValue(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.has("stringValue")) {
            return value.path("stringValue").asText("");
        }
        if (value.has("intValue")) {
            String raw = value.path("intValue").asText("0");
            try {
                return Long.parseLong(raw);
            } catch (NumberFormatException e) {
                return 0L;
            }
        }
        if (value.has("doubleValue")) {
            return value.path("doubleValue").asDouble(0);
        }
        if (value.has("boolValue")) {
            return value.path("boolValue").asBoolean(false);
        }
        if (value.has("arrayValue")) {
            List<Object> values = new ArrayList<>();
            for (JsonNode item : array(value.path("arrayValue").path("values"))) {
                values.add(jsonAnyValue(item));
            }
            return values;
        }
        if (value.has("kvlistValue")) {
            Map<String, Object> map = new LinkedHashMap<>();
            for (JsonNode kv : array(value.path("kvlistValue").path("values"))) {
                String k = text(kv, "key");
                if (k != null) {
                    map.put(k, jsonAnyValue(kv.path("value")));
                }
            }
            return map;
        }
        return null;
    }

    private static Map<String, Object> protoAttributes(List<KeyValue> attributes) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (KeyValue kv : attributes) {
            if (kv.getKey() != null && !kv.getKey().isBlank()) {
                out.put(kv.getKey(), protoAnyValue(kv.getValue()));
            }
        }
        return out;
    }

    private static Object protoAnyValue(AnyValue value) {
        return switch (value.getValueCase()) {
            case STRING_VALUE -> value.getStringValue();
            case BOOL_VALUE -> value.getBoolValue();
            case INT_VALUE -> value.getIntValue();
            case DOUBLE_VALUE -> value.getDoubleValue();
            case ARRAY_VALUE -> {
                List<Object> list = new ArrayList<>();
                for (AnyValue item : value.getArrayValue().getValuesList()) {
                    list.add(protoAnyValue(item));
                }
                yield list;
            }
            case KVLIST_VALUE -> {
                Map<String, Object> map = new LinkedHashMap<>();
                for (KeyValue kv : value.getKvlistValue().getValuesList()) {
                    map.put(kv.getKey(), protoAnyValue(kv.getValue()));
                }
                yield map;
            }
            case BYTES_VALUE -> Base64.getEncoder().encodeToString(value.getBytesValue().toByteArray());
            default -> null;
        };
    }

    private static String hex(ByteString bytes) {
        if (bytes == null || bytes.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(bytes.size() * 2);
        for (byte b : bytes.toByteArray()) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private static Instant protoInstant(long nanos) {
        if (nanos <= 0) {
            return null;
        }
        return Instant.ofEpochSecond(nanos / 1_000_000_000L, nanos % 1_000_000_000L);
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
            return protoInstant(Long.parseLong(raw.trim()));
        } catch (RuntimeException e) {
            return null;
        }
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

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
