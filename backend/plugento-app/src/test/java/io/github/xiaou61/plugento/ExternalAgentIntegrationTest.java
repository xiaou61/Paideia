package io.github.xiaou61.plugento;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "plugento.external-agents.enabled=true",
        "plugento.external-agents.workspace-dir=${java.io.tmpdir}/plugento-test/external-workspaces"
})
@ActiveProfiles("test")
class ExternalAgentIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort
    int port;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Test
    @DisplayName("外部运行底座：模块能力、底座 CRUD、创建 Agent 选择运行底座、外部会话与 ACP 运行全链路")
    void externalRuntimeBaseFlow() throws Exception {
        String access = login();

        HttpResponse<String> capabilities = get("/api/v1/capabilities", access);
        assertThat(capabilities.statusCode()).isEqualTo(200);
        assertThat(capabilities.body()).contains("external-agents").contains("external");
        JsonNode capabilitiesJson = JSON.readTree(capabilities.body());
        assertThat(capabilitiesJson.path("capabilities").toString()).contains("external-agents");
        assertThat(capabilitiesJson.path("modules").toString()).contains("external-agents");

        HttpResponse<String> status = get("/api/v1/admin/external-agents/status", access);
        assertThat(status.statusCode()).isEqualTo(200);
        JsonNode statusJson = JSON.readTree(status.body());
        assertThat(statusJson.path("enabled").asBoolean()).isTrue();
        assertThat(statusJson.path("sandboxModes").toString()).contains("LOCAL", "DOCKER");
        assertThat(statusJson.path("permissionModes").toString()).contains("READ_ONLY", "WORKSPACE_WRITE", "FULL_AUTO");

        HttpResponse<String> templates = get("/api/v1/admin/external-agents/templates", access);
        assertThat(templates.statusCode()).isEqualTo(200);
        assertThat(templates.body()).contains("claude-code", "codex", "pi");

        String key = "fake-acp-" + System.nanoTime();
        String script = Path.of("src/test/resources/fake_external_acp_agent.py").toAbsolutePath().toString();
        Map<String, Object> runtimeInput = new LinkedHashMap<>();
        runtimeInput.put("runtimeKey", key);
        runtimeInput.put("name", "Fake ACP " + key);
        runtimeInput.put("icon", "🧪");
        runtimeInput.put("category", "测试");
        runtimeInput.put("description", "fake external runtime base");
        runtimeInput.put("protocol", "ACP");
        runtimeInput.put("command", List.of("python", script));
        runtimeInput.put("sandboxMode", "LOCAL");
        runtimeInput.put("permissionMode", "WORKSPACE_WRITE");
        runtimeInput.put("env", Map.of("DEMO_ENV", "hello"));
        runtimeInput.put("secretEnv", Map.of("DEMO_SECRET", "s3cr3t-value"));
        runtimeInput.put("enabled", true);
        HttpResponse<String> createdRuntime = postJson("/api/v1/admin/external-agents", runtimeInput, access);
        assertThat(createdRuntime.statusCode()).as(createdRuntime.body()).isEqualTo(200);
        JsonNode runtimeJson = JSON.readTree(createdRuntime.body());
        long runtimeId = runtimeJson.get("id").asLong();
        assertThat(runtimeJson.path("secretKeys").toString()).contains("DEMO_SECRET");
        assertThat(createdRuntime.body()).doesNotContain("s3cr3t-value");

        long agentId = -1;
        long sessionId = -1;
        try {
            HttpResponse<String> list = get("/api/v1/admin/external-agents?page=1&size=50", access);
            assertThat(list.statusCode()).isEqualTo(200);
            assertThat(list.body()).contains(key).contains("claude-code", "codex", "pi").doesNotContain("s3cr3t-value");

            String agentName = "Fake 外部底座 Agent " + key;
            Map<String, Object> agentInput = new LinkedHashMap<>();
            agentInput.put("name", agentName);
            agentInput.put("description", "使用外部运行底座的 Agent");
            agentInput.put("icon", "🧪");
            agentInput.put("category", "测试");
            agentInput.put("runtimeKind", key);
            agentInput.put("enabled", true);
            HttpResponse<String> createdAgent = postJson("/api/v1/agent-profiles", agentInput, access);
            assertThat(createdAgent.statusCode()).as(createdAgent.body()).isEqualTo(200);
            JsonNode agentJson = JSON.readTree(createdAgent.body());
            agentId = agentJson.get("id").asLong();
            assertThat(agentJson.path("runtimeKind").asText()).isEqualTo(key);

            HttpResponse<String> agents = get("/api/v1/agents", access);
            assertThat(agents.statusCode()).isEqualTo(200);
            JsonNode externalAgent = null;
            for (JsonNode item : JSON.readTree(agents.body())) {
                if (item.path("id").asLong() == agentId) {
                    externalAgent = item;
                    break;
                }
            }
            assertThat(externalAgent).as("工作台 /agents 应包含使用外部运行底座的 Agent").isNotNull();
            assertThat(externalAgent.path("kind").asText()).isEqualTo("EXTERNAL");
            assertThat(externalAgent.path("runtimeKind").asText()).isEqualTo(key);

            HttpResponse<String> session = postJson("/api/v1/sessions",
                    Map.of("title", "外部底座测试", "agentProfileId", agentId), access);
            assertThat(session.statusCode()).as(session.body()).isEqualTo(200);
            JsonNode sessionJson = JSON.readTree(session.body());
            sessionId = sessionJson.get("id").asLong();
            assertThat(sessionJson.path("agentProfileId").asLong()).isEqualTo(agentId);
            assertThat(sessionJson.path("agentKind").asText()).isEqualTo(key);

            HttpResponse<String> started = postJson("/api/v1/sessions/" + sessionId + "/runs",
                    Map.of("content", "请检查工作区"), access);
            assertThat(started.statusCode()).as(started.body()).isEqualTo(200);
            long runId = JSON.readTree(started.body()).get("id").asLong();

            String finalStatus = awaitRun(access, runId);
            assertThat(finalStatus).as("外部底座运行最终状态").isEqualTo("COMPLETED");

            HttpResponse<String> detail = get("/api/v1/sessions/" + sessionId, access);
            assertThat(detail.statusCode()).isEqualTo(200);
            String messages = JSON.readTree(detail.body()).path("messages").toString();
            assertThat(messages).contains("外部 ACP 收到：请检查工作区", "（已授权）");

            HttpResponse<String> sse = get("/api/v1/runs/" + runId + "/events?afterSeq=0", access);
            assertThat(sse.statusCode()).isEqualTo(200);
            assertThat(sse.body()).contains("message.delta", "tool.started", "tool.finished", "run.finished");

            HttpResponse<String> audit = get("/api/v1/admin/audit-logs?page=1&size=20&action=external.create", access);
            assertThat(audit.statusCode()).isEqualTo(200);
            assertThat(audit.body()).contains("external.create").doesNotContain("s3cr3t-value");

            Map<String, Object> disable = new LinkedHashMap<>();
            disable.put("enabled", false);
            HttpResponse<String> patched = patchJson("/api/v1/admin/external-agents/" + runtimeId, disable, access);
            assertThat(patched.statusCode()).as(patched.body()).isEqualTo(200);
            HttpResponse<String> rejectedSession = postJson("/api/v1/sessions",
                    Map.of("title", "应被拒绝", "agentProfileId", agentId), access);
            assertThat(rejectedSession.statusCode()).isEqualTo(400);
        } finally {
            if (agentId > 0) {
                delete("/api/v1/agent-profiles/" + agentId, access);
            }
            if (sessionId > 0) {
                delete("/api/v1/sessions/" + sessionId, access);
            }
            delete("/api/v1/admin/external-agents/" + runtimeId, access);
        }
    }

    private String awaitRun(String access, long runId) throws Exception {
        long deadline = System.currentTimeMillis() + 20_000;
        String status = "RUNNING";
        while (System.currentTimeMillis() < deadline) {
            HttpResponse<String> response = get("/api/v1/runs/" + runId, access);
            assertThat(response.statusCode()).isEqualTo(200);
            JsonNode json = JSON.readTree(response.body());
            status = json.path("status").asText();
            if ("COMPLETED".equals(status) || "FAILED".equals(status) || "CANCELLED".equals(status)) {
                if ("FAILED".equals(status)) {
                    System.out.println("run failed: " + json.path("errorMessage").asText());
                }
                return status;
            }
            Thread.sleep(150);
        }
        return status;
    }

    private String login() throws Exception {
        HttpResponse<String> login = postJson("/api/v1/auth/login",
                Map.of("username", "admin", "password", "plugento-dev"), null);
        assertThat(login.statusCode()).isEqualTo(200);
        return JSON.readTree(login.body()).get("accessToken").asText();
    }

    private HttpResponse<String> postJson(String path, Object body, String token) throws Exception {
        return jsonRequest("POST", path, body, token);
    }

    private HttpResponse<String> patchJson(String path, Object body, String token) throws Exception {
        return jsonRequest("PATCH", path, body, token);
    }

    private HttpResponse<String> jsonRequest(String method, String path, Object body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).GET();
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> delete(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).DELETE();
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }
}
