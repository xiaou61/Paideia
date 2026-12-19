package io.github.xiaou61.plugento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.protobuf.ByteString;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.MetadataUtils;
import io.opentelemetry.proto.collector.trace.v1.ExportTraceServiceRequest;
import io.opentelemetry.proto.collector.trace.v1.TraceServiceGrpc;
import io.opentelemetry.proto.common.v1.AnyValue;
import io.opentelemetry.proto.common.v1.KeyValue;
import io.opentelemetry.proto.trace.v1.ResourceSpans;
import io.opentelemetry.proto.trace.v1.ScopeSpans;
import io.opentelemetry.proto.trace.v1.Span;
import io.opentelemetry.proto.trace.v1.Status.StatusCode;
import java.net.ServerSocket;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class TraceGrpcIntegrationTest {

    static int grpcPort;

    @DynamicPropertySource
    static void grpcProperties(DynamicPropertyRegistry registry) throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            grpcPort = socket.getLocalPort();
        }
        registry.add("plugento.trace.otlp-grpc-port", () -> grpcPort);
    }

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("OTLP/gRPC 端点：API Key 鉴权后接收 Protobuf span 并异步写入 trace_spans")
    void grpcExportIngestsSpanWithAuth() throws Exception {
        String traceId = UUID.randomUUID().toString().replace("-", "");
        String spanId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        ExportTraceServiceRequest request = ExportTraceServiceRequest.newBuilder()
                .addResourceSpans(ResourceSpans.newBuilder()
                        .setResource(io.opentelemetry.proto.resource.v1.Resource.newBuilder()
                                .addAttributes(kvLong("plugento.workspace_id", 1L)))
                        .addScopeSpans(ScopeSpans.newBuilder()
                                .addSpans(Span.newBuilder()
                                        .setTraceId(hexBytes(traceId))
                                        .setSpanId(hexBytes(spanId))
                                        .setName("grpc tool call")
                                        .setStartTimeUnixNano(1_700_000_000_000_000_000L)
                                        .setEndTimeUnixNano(1_700_000_000_500_000_000L)
                                        .addAttributes(kvString("gen_ai.tool.name", "grpc_tool"))
                                        .addAttributes(kvString("gen_ai.request.model", "grpc-model"))
                                        .setStatus(io.opentelemetry.proto.trace.v1.Status.newBuilder()
                                                .setCode(StatusCode.STATUS_CODE_OK))))
                        .build())
                .build();

        ManagedChannel channel = ManagedChannelBuilder.forAddress("127.0.0.1", grpcPort)
                .usePlaintext()
                .build();
        try {
            Metadata headers = new Metadata();
            headers.put(Metadata.Key.of("x-api-key", Metadata.ASCII_STRING_MARSHALLER), "test-otlp-key");
            TraceServiceGrpc.TraceServiceBlockingStub authorized = TraceServiceGrpc.newBlockingStub(channel)
                    .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers));
            authorized.export(request);

            String status = TraceTestSupport.awaitQuery(jdbcTemplate,
                    "SELECT status FROM trace_spans WHERE span_id = ? LIMIT 1", spanId);
            assertThat(status).isEqualTo("SUCCESS");
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT tool_name FROM trace_spans WHERE span_id = ?", String.class, spanId))
                    .isEqualTo("grpc_tool");
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT model FROM trace_spans WHERE span_id = ?", String.class, spanId))
                    .isEqualTo("grpc-model");

            TraceServiceGrpc.TraceServiceBlockingStub anonymous = TraceServiceGrpc.newBlockingStub(channel);
            assertThatThrownBy(() -> anonymous.export(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(error -> assertThat(((StatusRuntimeException) error).getStatus().getCode())
                            .isEqualTo(Status.Code.UNAUTHENTICATED));
        } finally {
            channel.shutdownNow();
        }
    }

    private static KeyValue kvString(String key, String value) {
        return KeyValue.newBuilder().setKey(key)
                .setValue(AnyValue.newBuilder().setStringValue(value)).build();
    }

    private static KeyValue kvLong(String key, long value) {
        return KeyValue.newBuilder().setKey(key)
                .setValue(AnyValue.newBuilder().setIntValue(value)).build();
    }

    private static ByteString hexBytes(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return ByteString.copyFrom(bytes);
    }
}
