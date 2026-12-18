package io.github.xiaou61.plugento.builtin.llm;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import io.github.xiaou61.plugento.kernel.api.model.ModelChunk;
import io.github.xiaou61.plugento.kernel.api.model.ModelEndpoint;
import io.github.xiaou61.plugento.kernel.api.model.ModelRequest;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OpenAiCompatibleModelProviderTest {

    @Test
    @DisplayName("解析 OpenAI 兼容 SSE：文本增量、tool_calls 拼装、usage、done 收尾")
    void parsesStreamingSseWithToolCallsAndUsage() throws IOException {
        AtomicReference<String> receivedAuth = new AtomicReference<>();
        AtomicReference<String> receivedBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            receivedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String sse = String.join("\n",
                    "data: {\"choices\":[{\"delta\":{\"content\":\"你\"}}]}",
                    "",
                    "data: {\"choices\":[{\"delta\":{\"content\":\"好\"}}]}",
                    "",
                    "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"call_1\",\"function\":{\"name\":\"excel__diff_tables\",\"arguments\":\"{\\\"key\\\":\"}}]}}]}",
                    "",
                    "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"function\":{\"arguments\":\"\\\"id\\\"}\"}}]}}]}",
                    "",
                    "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":12,\"completion_tokens\":34}}",
                    "",
                    "data: [DONE]",
                    "");
            byte[] bytes = sse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        try {
            OpenAiCompatibleModelProvider provider = new OpenAiCompatibleModelProvider();
            List<ModelChunk> chunks = new ArrayList<>();
            ModelRequest request = new ModelRequest(null, "1", "2",
                    List.of(new ChatMessage("system", "sys"), new ChatMessage("user", "hi")), List.of());
            provider.stream(request,
                    new ModelEndpoint("openai", "http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                            "test-model", "sk-test"),
                    chunks::add);

            StringBuilder text = new StringBuilder();
            for (ModelChunk chunk : chunks) {
                if (!chunk.done()) {
                    text.append(chunk.textDelta());
                }
            }
            assertThat(text.toString()).isEqualTo("你好");
            ModelChunk last = chunks.get(chunks.size() - 1);
            assertThat(last.done()).isTrue();
            assertThat(last.promptTokens()).isEqualTo(12);
            assertThat(last.completionTokens()).isEqualTo(34);
            assertThat(last.toolCalls()).hasSize(1);
            assertThat(last.toolCalls().get(0).id()).isEqualTo("call_1");
            assertThat(last.toolCalls().get(0).name()).isEqualTo("excel__diff_tables");
            assertThat(last.toolCalls().get(0).argumentsJson()).isEqualTo("{\"key\":\"id\"}");
            assertThat(receivedAuth.get()).isEqualTo("Bearer sk-test");
            assertThat(receivedBody.get()).contains("\"model\":\"test-model\"").contains("\"stream\":true");
        } finally {
            server.stop(0);
        }
    }
}
