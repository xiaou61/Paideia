package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.UnauthenticatedException;
import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import io.opentelemetry.proto.collector.trace.v1.ExportTraceServiceRequest;
import io.opentelemetry.proto.collector.trace.v1.ExportTraceServiceResponse;
import io.opentelemetry.proto.collector.trace.v1.TraceServiceGrpc;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** OTLP/gRPC 入口：与 HTTP 端点共用 TraceOtlpIngestor 映射，默认监听 4317（0 表示关闭）。 */
@Component
public class TraceOtlpGrpcServer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TraceOtlpGrpcServer.class);
    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> API_KEY =
            Metadata.Key.of("x-api-key", Metadata.ASCII_STRING_MARSHALLER);

    private final TraceOtlpIngestor ingestor;
    private final String apiKey;
    private final int port;
    private Server server;

    public TraceOtlpGrpcServer(TraceOtlpIngestor ingestor,
            @Value("${plugento.trace.otlp-api-key:}") String apiKey,
            @Value("${plugento.trace.otlp-grpc-port:4317}") int port) {
        this.ingestor = ingestor;
        this.apiKey = apiKey == null ? "" : apiKey;
        this.port = port;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (port <= 0) {
            return;
        }
        try {
            server = ServerBuilder.forPort(port)
                    .addService(new TraceServiceImpl())
                    .intercept(new AuthInterceptor())
                    .build()
                    .start();
            log.info("OTLP/gRPC 端点已启动，端口 {}", port);
        } catch (Exception e) {
            log.warn("OTLP/gRPC 端点启动失败（{}）：{}", port, e.getMessage());
        }
    }

    @PreDestroy
    public void stop() {
        if (server != null) {
            server.shutdown();
        }
    }

    private final class TraceServiceImpl extends TraceServiceGrpc.TraceServiceImplBase {
        @Override
        public void export(ExportTraceServiceRequest request,
                StreamObserver<ExportTraceServiceResponse> responseObserver) {
            try {
                ingestor.ingestProtobuf(request);
                responseObserver.onNext(ExportTraceServiceResponse.getDefaultInstance());
                responseObserver.onCompleted();
            } catch (RuntimeException e) {
                responseObserver.onError(Status.INTERNAL.withDescription(e.getMessage()).asRuntimeException());
            }
        }
    }

    private final class AuthInterceptor implements ServerInterceptor {
        @Override
        public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(ServerCall<ReqT, RespT> call,
                Metadata headers, ServerCallHandler<ReqT, RespT> next) {
            try {
                TraceOtlpController.checkApiKey(apiKey, headers.get(AUTHORIZATION), headers.get(API_KEY));
                return next.startCall(call, headers);
            } catch (UnauthenticatedException e) {
                call.close(Status.UNAUTHENTICATED.withDescription(e.getMessage()), new Metadata());
                return new ServerCall.Listener<>() {};
            }
        }
    }
}
