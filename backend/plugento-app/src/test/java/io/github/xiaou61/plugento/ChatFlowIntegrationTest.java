package io.github.xiaou61.plugento;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xiaou61.plugento.kernel.api.core.ToolCall;
import io.github.xiaou61.plugento.kernel.api.core.ToolResult;
import io.github.xiaou61.plugento.kernel.api.model.ModelChunk;
import io.github.xiaou61.plugento.kernel.api.model.ModelEndpoint;
import io.github.xiaou61.plugento.kernel.api.model.ModelProvider;
import io.github.xiaou61.plugento.kernel.api.model.ModelRequest;
import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import io.github.xiaou61.plugento.kernel.slot.SlotRegistry;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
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

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ChatFlowIntegrationTest {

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
    void stubModelProvider() {
        slotRegistry.register(SlotType.MODEL_PROVIDER, "test-stub", ModelProvider.class, new ModelProvider() {
            @Override
            public void stream(ModelRequest request, ModelEndpoint endpoint, Consumer<ModelChunk> onChunk) {
                assertThat(endpoint.model()).isEqualTo("stub-model");
                onChunk.accept(new ModelChunk("你好", List.of(), false, null, null));
                onChunk.accept(new ModelChunk("，世界", List.of(), false, null, null));
                onChunk.accept(new ModelChunk("", List.of(), true, 11, 22));
            }
        });
    }

    @Test
    @DisplayName("Cookie 会话登录 → 建会话 → 发消息 → SSE 流式回复 → 历史/用量落库；退出吊销与 CSRF 校验")
    void loginChatAndRefreshFlow() throws Exception {
        // 1. 登录
        HttpResponse<String> login = postJson("/api/v1/auth/login",
                Map.of("username", "admin", "password", "plugento-dev"), null);
        assertThat(login.statusCode()).isEqualTo(200);
        String setCookie = login.headers().firstValue("Set-Cookie").orElseThrow();
        assertThat(setCookie).contains("HttpOnly").contains("SameSite=Lax");
        assertThat(login.body()).doesNotContain("accessToken").doesNotContain("refreshToken");
        String access = setCookie.split(";", 2)[0];
        JsonNode loginJson = JSON.readTree(login.body());
        assertThat(loginJson.at("/user/role").asText()).isEqualTo("ADMIN");
        assertThat(loginJson.at("/user/workspaceId").asLong()).isEqualTo(1L);

        // 2. 未带 token 被 401
        HttpResponse<String> anonymous = get("/api/v1/sessions", null);
        assertThat(anonymous.statusCode()).isEqualTo(401);

        // 3. GET /auth/me
        HttpResponse<String> me = get("/api/v1/auth/me", access);
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(me.body()).get("username").asText()).isEqualTo("admin");

        // 4. 建 Agent + 建会话（绑定到该 Agent）
        String agentName = "集成测试 Agent " + System.nanoTime();
        HttpResponse<String> agentCreated = postJson("/api/v1/agent-profiles", Map.of(
                "name", agentName,
                "systemPrompt", "你是集成测试 Agent，请按技能组合回答",
                "icon", "🧪",
                "category", "研发",
                "skillKeys", List.of("excel-reconcile")), access);
        assertThat(agentCreated.statusCode()).isEqualTo(200);
        long agentId = JSON.readTree(agentCreated.body()).get("id").asLong();
        try {
            HttpResponse<String> agentsList = get("/api/v1/agents", access);
            assertThat(agentsList.statusCode()).isEqualTo(200);
            assertThat(agentsList.body()).contains(agentName);

            HttpResponse<String> created = postJson("/api/v1/sessions",
                    Map.of("title", "集成测试会话", "agentProfileId", agentId), access);
            assertThat(created.statusCode()).isEqualTo(200);
            JsonNode createdJson = JSON.readTree(created.body());
            long sessionId = createdJson.get("id").asLong();
            assertThat(createdJson.path("agentProfileId").asLong()).isEqualTo(agentId);

            // 4.1 会话列表统一分页
            HttpResponse<String> sessionsPage = get("/api/v1/sessions?page=1&size=1", access);
            assertThat(sessionsPage.statusCode()).isEqualTo(200);
            JsonNode sessionsPageJson = JSON.readTree(sessionsPage.body());
            assertThat(sessionsPageJson.path("page").asInt()).isEqualTo(1);
            assertThat(sessionsPageJson.path("size").asInt()).isEqualTo(1);
            assertThat(sessionsPageJson.path("total").asLong()).isGreaterThanOrEqualTo(1);
            assertThat(sessionsPageJson.path("items").size()).isLessThanOrEqualTo(1);
            assertThat(sessionsPageJson.path("items").toString()).contains("集成测试会话");
            assertThat(sessionsPageJson.path("items").toString()).contains("\"agentProfileId\":" + agentId);

        // 5. 发消息
        HttpResponse<String> started = postJson("/api/v1/sessions/" + sessionId + "/runs",
                Map.of("content", "你好"), access);
        assertThat(started.statusCode()).isEqualTo(200);
        long runId = JSON.readTree(started.body()).get("id").asLong();

        // 6. 订阅 SSE：收集到 run.finished 结束
        HttpResponse<String> sse = get("/api/v1/runs/" + runId + "/events?afterSeq=0", access);
        assertThat(sse.statusCode()).isEqualTo(200);
        String stream = sse.body();
        assertThat(stream).contains("event:run.started");
        assertThat(stream).contains("event:message.delta");
        assertThat(stream).contains("你好");
        assertThat(stream).contains("，世界");
        assertThat(stream).contains("event:message.done");
        assertThat(stream).contains("event:run.finished");
        assertThat(stream).contains("COMPLETED");

        // 7. run 状态与 token 用量落库
        HttpResponse<String> runResp = get("/api/v1/runs/" + runId, access);
        assertThat(runResp.statusCode()).isEqualTo(200);
        JsonNode runJson = JSON.readTree(runResp.body());
        assertThat(runJson.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(runJson.get("promptTokens").asInt()).isEqualTo(11);
        assertThat(runJson.get("completionTokens").asInt()).isEqualTo(22);

        // 8. 会话历史已保存
        HttpResponse<String> detail = get("/api/v1/sessions/" + sessionId, access);
        assertThat(detail.statusCode()).isEqualTo(200);
        JsonNode messages = JSON.readTree(detail.body()).get("messages");
        assertThat(messages.size()).isEqualTo(2);
        assertThat(messages.get(0).get("role").asText()).isEqualTo("USER");
        assertThat(messages.get(0).get("content").asText()).isEqualTo("你好");
        assertThat(messages.get(1).get("role").asText()).isEqualTo("ASSISTANT");
        assertThat(messages.get(1).get("content").asText()).isEqualTo("你好，世界");

        // 9. 异步 Trace：trace_runs / trace_spans / trace_events 与 usage_records 落库
        String llmStatus = TraceTestSupport.awaitQuery(jdbcTemplate,
                "SELECT status FROM trace_spans WHERE run_id = ? AND type = 'LLM_CALL' LIMIT 1", runId);
        assertThat(llmStatus).isEqualTo("SUCCESS");
        String llmRequestJson = jdbcTemplate.queryForObject(
                "SELECT request_summary FROM trace_spans WHERE run_id = ? AND type = 'LLM_CALL' LIMIT 1",
                String.class, runId);
        assertThat(llmRequestJson).contains("你是集成测试 Agent，请按技能组合回答");
        String traceRunStatus = TraceTestSupport.awaitQuery(jdbcTemplate,
                "SELECT status FROM trace_runs WHERE run_id = ? AND status = 'COMPLETED' LIMIT 1", runId);
        assertThat(traceRunStatus).isEqualTo("COMPLETED");
        assertThat(TraceTestSupport.awaitCount(jdbcTemplate,
                "SELECT COUNT(*) FROM trace_events WHERE run_id = ? AND type IN ('run.started','run.finished')",
                2, runId)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM usage_records WHERE run_id = ?", Integer.class, runId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT agent_profile_id FROM runs WHERE id = ?", Long.class, runId)).isEqualTo(agentId);

        // 9.1 管理端运行详情：步骤时间线接口从 Trace 库读取 trace_spans
        HttpResponse<String> stepsResp = get("/api/v1/admin/runs/" + runId + "/steps", access);
        assertThat(stepsResp.statusCode()).isEqualTo(200);
        JsonNode steps = JSON.readTree(stepsResp.body());
        assertThat(steps.isArray()).isTrue();
        assertThat(steps.size()).isGreaterThanOrEqualTo(1);
        assertThat(steps.toString()).contains("LLM_CALL").contains("SUCCESS");

        // 9.2 运行追踪聚合接口：trace_id / 步骤 / 事件 / 关联操作日志（审计互链）
        HttpResponse<String> traceResp = get("/api/v1/admin/runs/" + runId + "/trace", access);
        assertThat(traceResp.statusCode()).isEqualTo(200);
        JsonNode traceJson = JSON.readTree(traceResp.body());
        assertThat(traceJson.path("traceId").asText()).isNotBlank();
        assertThat(traceJson.path("steps").size()).isGreaterThanOrEqualTo(1);
        assertThat(traceJson.path("events").toString())
                .contains("run.started").contains("run.finished");
        assertThat(traceJson.path("auditLogs").toString()).contains("run.start");

        // 10. 会话退出即时吊销 + CSRF 同源校验 + 旧 refresh 接口已移除
        HttpResponse<String> secondLogin = postJson("/api/v1/auth/login",
                Map.of("username", "admin", "password", "plugento-dev"), null);
        String secondCookie = secondLogin.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];
        HttpRequest crossSite = HttpRequest.newBuilder(uri("/api/v1/sessions"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .header("Cookie", secondCookie)
                .header("Origin", "http://evil.example")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("title", "evil"))))
                .build();
        HttpResponse<String> blocked = http.send(crossSite, HttpResponse.BodyHandlers.ofString());
        assertThat(blocked.statusCode()).isEqualTo(403);
        HttpResponse<String> refreshGone = postJson("/api/v1/auth/refresh",
                Map.of("refreshToken", "any"), null);
        assertThat(refreshGone.statusCode()).isEqualTo(401);
        HttpResponse<String> logout = postJson("/api/v1/auth/logout", Map.of(), secondCookie);
        assertThat(logout.statusCode()).isEqualTo(204);
        assertThat(logout.headers().firstValue("Set-Cookie").orElse("")).contains("Max-Age=0");
        assertThat(get("/api/v1/auth/me", secondCookie).statusCode()).isEqualTo(401);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = 'auth.logout'", Integer.class))
                .isGreaterThanOrEqualTo(1);
        assertThat(get("/api/v1/auth/me", access).statusCode()).isEqualTo(200);

        // 11. 删会话与测试 Agent
        HttpResponse<String> deleted = delete("/api/v1/sessions/" + sessionId, access);
        assertThat(deleted.statusCode()).isEqualTo(204);
        } finally {
            HttpResponse<String> deletedAgent = delete("/api/v1/agent-profiles/" + agentId, access);
            assertThat(deletedAgent.statusCode()).isEqualTo(204);
        }
    }

    private HttpResponse<String> postJson(String path, Object body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        if (token != null) {
            builder.header("Cookie", token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).GET();
        if (token != null) {
            builder.header("Cookie", token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> delete(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).DELETE();
        if (token != null) {
            builder.header("Cookie", token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }
}
