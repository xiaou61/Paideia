package io.github.xiaou61.plugento;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xiaou61.plugento.kernel.api.core.ToolDescriptor;
import io.github.xiaou61.plugento.kernel.api.model.ModelChunk;
import io.github.xiaou61.plugento.kernel.api.model.ModelEndpoint;
import io.github.xiaou61.plugento.kernel.api.model.ModelProvider;
import io.github.xiaou61.plugento.kernel.api.model.ModelRequest;
import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import io.github.xiaou61.plugento.kernel.slot.SlotRegistry;
import io.github.xiaou61.plugento.kernel.tool.ToolRegistry;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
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
class AdminApiIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort
    int port;

    @Autowired
    SlotRegistry slotRegistry;

    @Autowired
    ToolRegistry toolRegistry;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @Test
    @DisplayName("管理端闭环：扩展启停、槽位绑定、助手、模型 Profile（密钥加密）、成员、运行记录；非管理员 403")
    void adminEndpointsFlow() throws Exception {
        String adminToken = login("admin", "plugento-dev");

        // 1. 扩展列表 & 启停
        HttpResponse<String> exts = send("GET", "/api/v1/extensions", null, adminToken);
        assertThat(exts.statusCode()).isEqualTo(200);
        JsonNode extPage = JSON.readTree(exts.body());
        assertThat(extPage.path("page").asInt()).isEqualTo(1);
        assertThat(extPage.path("size").asInt()).isEqualTo(10);
        assertThat(extPage.path("total").asLong()).isGreaterThanOrEqualTo(6);
        assertThat(extPage.path("items").toString()).contains("excel").contains("builtin-harness-default");

        // 统一分页：page / size 生效
        HttpResponse<String> pagedExts = send("GET", "/api/v1/extensions?page=1&size=2", null, adminToken);
        JsonNode pagedExtPage = JSON.readTree(pagedExts.body());
        assertThat(pagedExtPage.path("items").size()).isEqualTo(2);
        assertThat(pagedExtPage.path("size").asInt()).isEqualTo(2);
        assertThat(pagedExtPage.path("total").asLong()).isGreaterThanOrEqualTo(6);

        try {
            HttpResponse<String> disabled = send("PATCH", "/api/v1/extensions/excel",
                    Map.of("enabled", false), adminToken);
            assertThat(disabled.statusCode()).isEqualTo(200);
            assertThat(JSON.readTree(disabled.body()).get("enabled").asBoolean()).isFalse();
            List<ToolDescriptor> toolsWhileDisabled = toolRegistry.listDescriptors();
            assertThat(toolsWhileDisabled.stream().map(ToolDescriptor::name)).doesNotContain("excel__diff_tables");
        } finally {
            HttpResponse<String> enabled = send("PATCH", "/api/v1/extensions/excel",
                    Map.of("enabled", true), adminToken);
            assertThat(enabled.statusCode()).isEqualTo(200);
        }
        assertThat(toolRegistry.listDescriptors().stream().map(ToolDescriptor::name))
                .contains("excel__diff_tables");

        // 1.1 上传 zip 安装插件
        HttpResponse<String> installed = uploadZip(buildTestPluginZip(), "test-zip-plugin.zip", adminToken);
        assertThat(installed.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(installed.body()).get("id").asText()).isEqualTo("test-zip-plugin");
        HttpResponse<String> afterInstall = send("GET", "/api/v1/extensions?page=1&size=50", null, adminToken);
        assertThat(afterInstall.body()).contains("test-zip-plugin");

        // 2. 槽位列表与切换绑定
        responderProvider();
        HttpResponse<String> slots = send("GET", "/api/v1/slots", null, adminToken);
        assertThat(slots.statusCode()).isEqualTo(200);
        JsonNode slotList = JSON.readTree(slots.body());
        assertThat(slotList.toString()).contains("MODEL_PROVIDER").contains("builtin-llm-openai");
        HttpResponse<String> bound = send("PUT", "/api/v1/slots/MODEL_PROVIDER/binding",
                Map.of("extensionId", "alt-model"), adminToken);
        assertThat(bound.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(bound.body()).toString()).contains("alt-model");
        HttpResponse<String> restored = send("PUT", "/api/v1/slots/MODEL_PROVIDER/binding",
                Map.of("extensionId", "builtin-llm-openai"), adminToken);
        assertThat(restored.statusCode()).isEqualTo(200);

        // 3. 助手 CRUD
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("name", "测试助手");
        profile.put("description", "集成测试助手");
        profile.put("systemPrompt", "你是测试助手");
        profile.put("isDefault", true);
        HttpResponse<String> createdProfile = send("POST", "/api/v1/agent-profiles", profile, adminToken);
        assertThat(createdProfile.statusCode()).isEqualTo(200);
        long profileId = JSON.readTree(createdProfile.body()).get("id").asLong();
        try {
            HttpResponse<String> patchedProfile = send("PATCH", "/api/v1/agent-profiles/" + profileId,
                    Map.of("name", "测试助手-改"), adminToken);
            assertThat(patchedProfile.statusCode()).isEqualTo(200);
            assertThat(JSON.readTree(patchedProfile.body()).get("name").asText()).isEqualTo("测试助手-改");
            HttpResponse<String> profiles = send("GET", "/api/v1/agent-profiles?page=1&size=50", null, adminToken);
            JsonNode profilePage = JSON.readTree(profiles.body());
            assertThat(profilePage.path("total").asLong()).isGreaterThanOrEqualTo(1);
            assertThat(profilePage.path("items").toString()).contains("测试助手-改");
        } finally {
            HttpResponse<String> deleted = send("DELETE", "/api/v1/agent-profiles/" + profileId, null, adminToken);
            assertThat(deleted.statusCode()).isEqualTo(204);
        }

        // 4. 模型 Profile：密钥加密、不回显
        Map<String, Object> llm = new LinkedHashMap<>();
        llm.put("name", "测试模型");
        llm.put("providerKind", "openai");
        llm.put("baseUrl", "http://stub.invalid/v1");
        llm.put("model", "stub-model");
        llm.put("apiKey", "sk-secret-integration-test");
        llm.put("isDefault", false);
        HttpResponse<String> createdLlm = send("POST", "/api/v1/llm-profiles", llm, adminToken);
        assertThat(createdLlm.statusCode()).isEqualTo(200);
        long llmId = JSON.readTree(createdLlm.body()).get("id").asLong();
        try {
            assertThat(createdLlm.body()).doesNotContain("sk-secret-integration-test");
            assertThat(JSON.readTree(createdLlm.body()).get("hasApiKey").asBoolean()).isTrue();
            String stored = jdbcTemplate.queryForObject(
                    "SELECT api_key_enc FROM llm_profiles WHERE id = ?", String.class, llmId);
            assertThat(stored).startsWith("enc:v1:");
            HttpResponse<String> updatedLlm = send("PATCH", "/api/v1/llm-profiles/" + llmId,
                    Map.of("model", "stub-model-2"), adminToken);
            assertThat(updatedLlm.statusCode()).isEqualTo(200);
            assertThat(JSON.readTree(updatedLlm.body()).get("model").asText()).isEqualTo("stub-model-2");
            assertThat(JSON.readTree(updatedLlm.body()).get("hasApiKey").asBoolean()).isTrue();
        } finally {
            HttpResponse<String> deleted = send("DELETE", "/api/v1/llm-profiles/" + llmId, null, adminToken);
            assertThat(deleted.statusCode()).isEqualTo(204);
        }

        // 5. 成员管理 + 非管理员 403
        String memberName = "member_" + System.nanoTime();
        Map<String, Object> member = new LinkedHashMap<>();
        member.put("username", memberName);
        member.put("password", "member-pass-123");
        member.put("displayName", "普通成员");
        member.put("role", "MEMBER");
        HttpResponse<String> createdMember = send("POST", "/api/v1/members", member, adminToken);
        assertThat(createdMember.statusCode()).isEqualTo(200);
        long memberId = JSON.readTree(createdMember.body()).get("id").asLong();
        try {
            String memberToken = login(memberName, "member-pass-123");
            HttpResponse<String> forbidden = send("GET", "/api/v1/extensions", null, memberToken);
            assertThat(forbidden.statusCode()).isEqualTo(403);
            HttpResponse<String> members = send("GET", "/api/v1/members?page=1&size=50", null, adminToken);
            JsonNode memberPage = JSON.readTree(members.body());
            assertThat(memberPage.path("total").asLong()).isGreaterThanOrEqualTo(2);
            assertThat(memberPage.path("items").toString()).contains(memberName);
            HttpResponse<String> forbiddenLogs = send("GET", "/api/v1/admin/audit-logs", null, memberToken);
            assertThat(forbiddenLogs.statusCode()).isEqualTo(403);
        } finally {
            HttpResponse<String> deleted = send("DELETE", "/api/v1/members/" + memberId, null, adminToken);
            assertThat(deleted.statusCode()).isEqualTo(204);
        }

        // 6. 运行记录（统一分页响应）
        HttpResponse<String> runs = send("GET", "/api/v1/admin/runs?page=1&size=10", null, adminToken);
        assertThat(runs.statusCode()).isEqualTo(200);
        JsonNode runPage = JSON.readTree(runs.body());
        assertThat(runPage.path("items").isArray()).isTrue();
        assertThat(runPage.path("page").asInt()).isEqualTo(1);

        // 7. 操作日志：登录与所有写操作被统一记录，支持分页与筛选
        HttpResponse<String> logs = send("GET", "/api/v1/admin/audit-logs?page=1&size=20", null, adminToken);
        assertThat(logs.statusCode()).isEqualTo(200);
        JsonNode logPage = JSON.readTree(logs.body());
        assertThat(logPage.path("items").isArray()).isTrue();
        assertThat(logPage.path("total").asLong()).isGreaterThan(0);
        String logItems = logPage.path("items").toString();
        assertThat(logItems).contains("auth.login").contains("extension.update").contains("admin");
        HttpResponse<String> filteredLogs = send(
                "GET", "/api/v1/admin/audit-logs?page=1&size=10&action=extension.update", null, adminToken);
        JsonNode filteredPage = JSON.readTree(filteredLogs.body());
        assertThat(filteredPage.path("items").size()).isGreaterThan(0);
        assertThat(filteredPage.path("items").toString()).contains("extension.update");
        HttpResponse<String> onePerPage = send("GET", "/api/v1/admin/audit-logs?page=1&size=1", null, adminToken);
        assertThat(JSON.readTree(onePerPage.body()).path("items").size()).isEqualTo(1);
    }

    private byte[] buildTestPluginZip() throws Exception {
        String manifest = """
                {
                  "apiVersion": "plugento/v1",
                  "id": "test-zip-plugin",
                  "name": "ZIP 测试插件",
                  "version": "0.1.0",
                  "kind": "ui",
                  "description": "zip 安装测试（无 runtime 的 UI 扩展）",
                  "trustLevel": "community",
                  "skills": []
                }
                """;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("plugin.json"));
            zip.write(manifest.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return out.toByteArray();
    }

    private HttpResponse<String> uploadZip(byte[] zipBytes, String fileName, String token) throws Exception {
        String boundary = "----plugento-" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + fileName + "\"\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.write("Content-Type: application/zip\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        body.write(zipBytes);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(uri("/api/v1/extensions/install"))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private void responderProvider() {
        slotRegistry.offer(SlotType.MODEL_PROVIDER, "alt-model", ModelProvider.class, new ModelProvider() {
            @Override
            public void stream(ModelRequest request, ModelEndpoint endpoint, Consumer<ModelChunk> onChunk) {
                onChunk.accept(new ModelChunk("alt", List.of(), false, null, null));
                onChunk.accept(new ModelChunk("", List.of(), true, 1, 1));
            }
        });
    }

    private String login(String username, String password) throws Exception {
        HttpResponse<String> response = send("POST", "/api/v1/auth/login",
                Map.of("username", username, "password", password), null);
        assertThat(response.statusCode()).isEqualTo(200);
        return JSON.readTree(response.body()).get("accessToken").asText();
    }

    private HttpResponse<String> send(String method, String path, Object body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));
        if (body != null) {
            builder.header("Content-Type", "application/json");
            builder.method(method, HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }
}
