package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.UnauthenticatedException;
import io.github.xiaou61.plugento.common.util.Json;
import io.opentelemetry.proto.collector.trace.v1.ExportTraceServiceRequest;
import io.opentelemetry.proto.collector.trace.v1.ExportTraceServiceResponse;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * 对外 OTLP/HTTP 端点：支持 JSON（application/json）与 Protobuf（application/x-protobuf）上报。
 * 路径遵循 OTLP 约定 {@code POST /v1/traces}。
 */
@RestController
public class TraceOtlpController {

    private final TraceOtlpIngestor ingestor;
    private final String apiKey;

    public TraceOtlpController(TraceOtlpIngestor ingestor,
            @Value("${plugento.trace.otlp-api-key:}") String apiKey) {
        this.ingestor = ingestor;
        this.apiKey = apiKey == null ? "" : apiKey;
    }

    @PostMapping(value = "/v1/traces", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> tracesJson(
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
        ingestor.ingestJson(root);
        return Map.of();
    }

    @PostMapping(value = "/v1/traces", consumes = "application/x-protobuf")
    public ResponseEntity<byte[]> tracesProtobuf(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "x-api-key", required = false) String headerKey,
            @RequestBody byte[] body) throws Exception {
        checkAuth(authorization, headerKey);
        ExportTraceServiceRequest request;
        try {
            request = ExportTraceServiceRequest.parseFrom(body);
        } catch (Exception e) {
            throw new IllegalArgumentException("OTLP Protobuf 请求无法解析");
        }
        ingestor.ingestProtobuf(request);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/x-protobuf"))
                .body(ExportTraceServiceResponse.getDefaultInstance().toByteArray());
    }

    static void checkApiKey(String expected, String authorization, String headerKey) {
        if (expected == null || expected.isBlank()) {
            return;
        }
        String bearer = authorization != null && authorization.startsWith("Bearer ")
                ? authorization.substring(7).trim()
                : null;
        if (!expected.equals(bearer) && !expected.equals(headerKey)) {
            throw new UnauthenticatedException("OTLP API Key 无效");
        }
    }

    private void checkAuth(String authorization, String headerKey) {
        checkApiKey(apiKey, authorization, headerKey);
    }
}
