package io.github.xiaou61.plugento;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "plugento.gateway.enabled=true",
        "plugento.gateway.admin-token=gw-test-internal-token"
})
@ActiveProfiles("test")
class GatewayAdminProxyIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final AtomicReference<String> lastAuth = new AtomicReference<>();
    private static final AtomicReference<String> lastMethod = new AtomicReference<>();
    private static final AtomicReference<String> lastBody = new AtomicReference<>();
    private static HttpServer fakeGateway;

    @LocalServerPort
    int port;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @BeforeAll
    static void startFakeGateway() throws IOException {
        fakeGateway = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fakeGateway.createContext("/admin/api/overview", exchange -> {
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = "{\"ok\":true,\"source\":\"fake-gateway\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        fakeGateway.createContext("/admin/api/providers", exchange -> {
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastMethod.set(exchange.getRequestMethod());
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = "{\"id\":1,\"name\":\"proxied\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        fakeGateway.createContext("/admin/api/stream", exchange -> {
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream; charset=utf-8");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write("data: {\"type\":\"request.started\"}\n\n".getBytes(StandardCharsets.UTF_8));
                out.flush();
                try {
                    Thread.sleep(80);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                out.write("data: {\"type\":\"request.completed\"}\n\n".getBytes(StandardCharsets.UTF_8));
                out.flush();
            }
        });
        fakeGateway.start();
    }

    @AfterAll
    static void stopFakeGateway() {
        if (fakeGateway != null) {
            fakeGateway.stop(0);
        }
    }

    @DynamicPropertySource
    static void gatewayProperties(DynamicPropertyRegistry registry) {
        registry.add("plugento.gateway.base-url",
                () -> "http://127.0.0.1:" + fakeGateway.getAddress().getPort());
    }

    @Test
    @DisplayName("网关管理代理：能力清单、JWT 鉴权、内部 Token 注入、SSE 透传与写操作审计")
    void gatewayAdminProxyFlow() throws Exception {
        HttpResponse<String> anonymous = send("GET", "/api/v1/admin/gateway/overview", null, null, null);
        assertThat(anonymous.statusCode()).isEqualTo(401);

        String access = login();
        HttpResponse<String> capabilities = send("GET", "/api/v1/capabilities", null, access, null);
        assertThat(capabilities.statusCode()).isEqualTo(200);
        assertThat(capabilities.body()).contains("model-gateway").contains("\"gateway\"");

        lastAuth.set(null);
        HttpResponse<String> overview = send("GET", "/api/v1/admin/gateway/overview", null, access, null);
        assertThat(overview.statusCode()).as(overview.body()).isEqualTo(200);
        assertThat(overview.body()).contains("fake-gateway");
        assertThat(lastAuth.get()).isEqualTo("Bearer gw-test-internal-token");

        lastMethod.set(null);
        lastBody.set(null);
        HttpResponse<String> created = send("POST", "/api/v1/admin/gateway/providers",
                Map.of("name", "proxied"), access, "application/json");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(200);
        assertThat(created.body()).contains("proxied");
        assertThat(lastMethod.get()).isEqualTo("POST");
        assertThat(lastBody.get()).contains("\"name\":\"proxied\"");
        assertThat(lastAuth.get()).isEqualTo("Bearer gw-test-internal-token");

        HttpResponse<String> stream = send("GET", "/api/v1/admin/gateway/stream", null, access, null);
        assertThat(stream.statusCode()).isEqualTo(200);
        assertThat(stream.headers().firstValue("Content-Type").orElse("")).contains("text/event-stream");
        assertThat(stream.body()).contains("request.started").contains("request.completed");

        HttpResponse<String> unknown = send("GET", "/api/v1/admin/gateway/not-allowed", null, access, null);
        assertThat(unknown.statusCode()).isEqualTo(404);
    }

    private String login() throws Exception {
        HttpResponse<String> login = send("POST", "/api/v1/auth/login",
                Map.of("username", "admin", "password", "plugento-dev"), null, "application/json");
        assertThat(login.statusCode()).isEqualTo(200);
        JsonNode node = JSON.readTree(login.body());
        return node.get("accessToken").asText();
    }

    private HttpResponse<String> send(String method, String path, Object body, String token, String contentType)
            throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(20));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            if (contentType != null) {
                builder.header("Content-Type", contentType);
            }
            builder.method(method, HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
