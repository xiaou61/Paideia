package io.github.xiaou61.plugento;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import io.github.xiaou61.plugento.kernel.api.core.ToolCall;
import io.github.xiaou61.plugento.kernel.api.model.ModelChunk;
import io.github.xiaou61.plugento.kernel.api.model.ModelEndpoint;
import io.github.xiaou61.plugento.kernel.api.model.ModelProvider;
import io.github.xiaou61.plugento.kernel.api.model.ModelRequest;
import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import io.github.xiaou61.plugento.kernel.slot.SlotRegistry;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 验证 community 信任等级的插件：即使工具声明只读，也必须先经过确认卡。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class CommunityPluginTrustTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort
    int port;

    @Autowired
    SlotRegistry slotRegistry;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @BeforeEach
    void scriptedProvider() {
        slotRegistry.register(SlotType.MODEL_PROVIDER, "test-trust-stub", ModelProvider.class, new ModelProvider() {
            @Override
            public void stream(ModelRequest request, ModelEndpoint endpoint, Consumer<ModelChunk> onChunk) {
                List<ChatMessage> messages = request.messages();
                long toolMessages = messages.stream().filter(m -> "tool".equals(m.role())).count();
                if (toolMessages == 0) {
                    String args = JSON.writeValueAsString(Map.of("text", "hello world"));
                    onChunk.accept(new ModelChunk("", List.of(new ToolCall("call_wc", "text-tools__word_count", args)),
                            true, 3, 2));
                } else {
                    onChunk.accept(new ModelChunk("统计完成：2 个词。", List.of(), true, 2, 3));
                }
            }
        });
    }

    @Test
    @DisplayName("community 插件的只读工具也会弹出 confirmation.required，确认后才返回结果")
    void communityReadOnlyToolRequiresConfirmation() throws Exception {
        HttpResponse<String> login = postJson("/api/v1/auth/login",
                Map.of("username", "admin", "password", "plugento-dev"), null);
        String token = JSON.readTree(login.body()).get("accessToken").asText();
        long sessionId = JSON.readTree(postJson("/api/v1/sessions", Map.of("title", "信任等级测试"), token).body())
                .get("id").asLong();
        long runId = JSON.readTree(postJson("/api/v1/sessions/" + sessionId + "/runs",
                Map.of("content", "统计 hello world"), token).body()).get("id").asLong();

        boolean confirmationSeen = false;
        StringBuilder eventsLog = new StringBuilder();
        HttpRequest request = HttpRequest.newBuilder(uri("/api/v1/runs/" + runId + "/events?afterSeq=0"))
                .timeout(Duration.ofSeconds(60))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
            String currentEvent = null;
            String currentData = null;
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    if (currentEvent != null && currentData != null) {
                        eventsLog.append(currentEvent).append(' ');
                        if ("confirmation.required".equals(currentEvent)) {
                            confirmationSeen = true;
                            JsonNode data = JSON.readTree(currentData);
                            assertThat(data.get("toolName").asText()).isEqualTo("text-tools__word_count");
                            HttpResponse<String> confirm = postJson("/api/v1/runs/" + runId + "/confirm",
                                    Map.of("stepId", data.get("stepId").asLong(), "approve", true), token);
                            assertThat(confirm.statusCode()).isEqualTo(204);
                        }
                    }
                    currentEvent = null;
                    currentData = null;
                    continue;
                }
                if (line.startsWith("event:")) {
                    currentEvent = line.substring(6).trim();
                } else if (line.startsWith("data:")) {
                    currentData = line.substring(5).trim();
                }
            }
        }
        assertThat(confirmationSeen).as("community 只读工具必须先确认").isTrue();
        assertThat(eventsLog.toString()).contains("tool.finished").contains("run.finished");

        String stepStatus = TraceTestSupport.awaitQuery(jdbcTemplate,
                "SELECT status FROM trace_spans WHERE run_id = ? AND tool_name = 'text-tools__word_count' LIMIT 1",
                runId);
        assertThat(stepStatus).isEqualTo("SUCCESS");
        String responseJson = jdbcTemplate.queryForObject(
                "SELECT response_summary FROM trace_spans WHERE run_id = ? AND tool_name = 'text-tools__word_count' LIMIT 1",
                String.class, runId);
        assertThat(responseJson).contains("words").contains("2");
    }

    private HttpResponse<String> postJson(String path, Object body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }
}
