package io.github.xiaou61.plugento.kernel.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import io.github.xiaou61.plugento.kernel.api.admin.LlmProfileApi;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LlmProfileServiceTest {

    @Test
    @DisplayName("拉取模型列表：Bearer 鉴权、解析 data[].id 并排序")
    void fetchModelsParsesAndSorts() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicReference<String> auth = new AtomicReference<>();
        server.createContext("/v1/models", exchange -> {
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = "{\"data\":[{\"id\":\"model-b\"},{\"id\":\"model-a\"},{\"id\":\"model-b\"}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        try {
            LlmProfileService service = new LlmProfileService(null, null);
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/";
            assertThat(service.fetchModels(1L, new LlmProfileApi.ModelListRequest(baseUrl, "test-key")))
                    .containsExactly("model-a", "model-b");
            assertThat(auth.get()).isEqualTo("Bearer test-key");
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("拉取模型列表：缺少 Base URL / API Key 或上游非 2xx 时给出明确错误")
    void fetchModelsValidatesInputAndUpstreamStatus() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/models", exchange -> {
            byte[] body = "{\"error\":\"unauthorized\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(401, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        try {
            LlmProfileService service = new LlmProfileService(null, null);
            assertThatThrownBy(() -> service.fetchModels(1L, new LlmProfileApi.ModelListRequest("", "k")))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Base URL");
            assertThatThrownBy(() -> service.fetchModels(1L, new LlmProfileApi.ModelListRequest("http://127.0.0.1", "")))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("API Key");
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
            assertThatThrownBy(() -> service.fetchModels(1L, new LlmProfileApi.ModelListRequest(baseUrl, "k")))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("401");
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("上下文窗口：超出 1024 ~ 10000000 范围时拒绝")
    void createValidatesContextWindow() {
        LlmProfileService service = new LlmProfileService(null, null);
        LlmProfileApi.LlmProfileInput tooSmall = new LlmProfileApi.LlmProfileInput(
                "m", "openai", "http://127.0.0.1/v1", "model", 512, "", false, true);
        LlmProfileApi.LlmProfileInput tooLarge = new LlmProfileApi.LlmProfileInput(
                "m", "openai", "http://127.0.0.1/v1", "model", 20_000_000, "", false, true);
        assertThatThrownBy(() -> service.create(1L, tooSmall))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("上下文窗口");
        assertThatThrownBy(() -> service.create(1L, tooLarge))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("上下文窗口");
    }
}
