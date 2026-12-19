package io.github.xiaou61.plugento;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xiaou61.plugento.kernel.api.core.ToolDescriptor;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionConfigProvider;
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
    ExtensionConfigProvider extensionConfigProvider;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @Test
    @DisplayName("管理端闭环：扩展启停、槽位绑定、助手、模型 Profile（密钥加密）、成员、运行记录；非管理员 403")
    void adminEndpointsFlow() throws Exception {
        String adminToken = login("admin", "plugento-dev");
        // 默认配置下可选模块（外部 Agent）关闭：能力清单不包含它，对应管理接口 404
        HttpResponse<String> capabilities = send("GET", "/api/v1/capabilities", null, adminToken);
        assertThat(capabilities.statusCode()).isEqualTo(200);
        assertThat(capabilities.body()).doesNotContain("external-agents").doesNotContain("model-gateway");
        HttpResponse<String> externalStatus = send("GET", "/api/v1/admin/external-agents/status", null, adminToken);
        assertThat(externalStatus.statusCode()).isEqualTo(404);
        HttpResponse<String> gatewayStatus = send("GET", "/api/v1/admin/gateway/overview", null, adminToken);
        assertThat(gatewayStatus.statusCode()).isEqualTo(404);
        HttpResponse<String> failedLogin = send("POST", "/api/v1/auth/login",
                Map.of("username", "admin", "password", "wrong-password-123"), null);
        assertThat(failedLogin.statusCode()).isEqualTo(401);

        // 1. 扩展列表 & 启停
        HttpResponse<String> exts = send("GET", "/api/v1/extensions?page=1&size=50", null, adminToken);
        assertThat(exts.statusCode()).isEqualTo(200);
        JsonNode extPage = JSON.readTree(exts.body());
        assertThat(extPage.path("page").asInt()).isEqualTo(1);
        assertThat(extPage.path("size").asInt()).isEqualTo(50);
        assertThat(extPage.path("total").asLong()).isGreaterThanOrEqualTo(16);
        assertThat(extPage.path("items").toString()).contains("excel").contains("builtin-harness-default");

        // 统一分页：page / size 生效
        HttpResponse<String> pagedExts = send("GET", "/api/v1/extensions?page=1&size=2", null, adminToken);
        JsonNode pagedExtPage = JSON.readTree(pagedExts.body());
        assertThat(pagedExtPage.path("items").size()).isEqualTo(2);
        assertThat(pagedExtPage.path("size").asInt()).isEqualTo(2);
        assertThat(pagedExtPage.path("total").asLong()).isGreaterThanOrEqualTo(16);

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

        // 1.1 上传 zip 安装插件、升级与回滚
        HttpResponse<String> installed = uploadZip(buildTestPluginZip("0.1.0"), "test-zip-plugin.zip", adminToken);
        assertThat(installed.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(installed.body()).get("id").asText()).isEqualTo("test-zip-plugin");
        HttpResponse<String> afterInstall = send("GET", "/api/v1/extensions?page=1&size=50", null, adminToken);
        assertThat(afterInstall.body()).contains("test-zip-plugin");

        HttpResponse<String> upgraded = uploadZip(buildTestPluginZip("0.2.0"), "test-zip-plugin.zip", adminToken);
        assertThat(upgraded.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(upgraded.body()).get("version").asText()).isEqualTo("0.2.0");
        HttpResponse<String> versions = send(
                "GET", "/api/v1/extensions/test-zip-plugin/versions", null, adminToken);
        assertThat(versions.statusCode()).isEqualTo(200);
        assertThat(versions.body()).contains("0.1.0").contains("0.2.0");
        HttpResponse<String> rolledBack = send(
                "POST", "/api/v1/extensions/test-zip-plugin/versions/0.1.0/rollback", null, adminToken);
        assertThat(rolledBack.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(rolledBack.body()).get("version").asText()).isEqualTo("0.1.0");

        // 1.2 扩展配置（普通值回显 + secret 加密不回显）与日志/健康
        HttpResponse<String> configResp = send("GET", "/api/v1/extensions/text-tools/config", null, adminToken);
        assertThat(configResp.statusCode()).isEqualTo(200);
        JsonNode configNode = JSON.readTree(configResp.body());
        assertThat(configNode.path("fields").toString()).contains("maxTextLength").contains("apiToken");
        Map<String, Object> configValues = new LinkedHashMap<>();
        configValues.put("maxTextLength", "500");
        configValues.put("apiToken", "cfg-secret-token");
        HttpResponse<String> savedConfig = send("PUT", "/api/v1/extensions/text-tools/config",
                Map.of("values", configValues), adminToken);
        assertThat(savedConfig.statusCode()).isEqualTo(200);
        assertThat(savedConfig.body()).doesNotContain("cfg-secret-token");
        JsonNode savedConfigNode = JSON.readTree(savedConfig.body());
        assertThat(savedConfigNode.at("/values/maxTextLength").asText()).isEqualTo("500");
        assertThat(savedConfigNode.path("configuredSecrets").toString()).contains("apiToken");
        assertThat(extensionConfigProvider.configEnv("text-tools"))
                .containsEntry("PLUGENTO_CONFIG_maxTextLength", "500")
                .containsEntry("PLUGENTO_CONFIG_apiToken", "cfg-secret-token");
        HttpResponse<String> logsResp = send("GET", "/api/v1/extensions/excel/logs?tail=10", null, adminToken);
        assertThat(logsResp.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(logsResp.body()).get("extensionId").asText()).isEqualTo("excel");
        HttpResponse<String> healthResp = send("GET", "/api/v1/extensions/excel/health", null, adminToken);
        assertThat(healthResp.statusCode()).isEqualTo(200);

        // 1.3 Agent 图标上传（管理端鉴权 + 公开读取）
        byte[] iconBytes = new byte[] {
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };
        HttpResponse<String> iconUpload = uploadBytes("/api/v1/agent-profiles/icon", "icon.png",
                "image/png", iconBytes, adminToken);
        assertThat(iconUpload.statusCode()).isEqualTo(200);
        String iconUrl = JSON.readTree(iconUpload.body()).get("url").asText();
        assertThat(iconUrl).startsWith("/api/v1/agent-icons/").endsWith(".png");
        HttpResponse<String> iconGet = send("GET", iconUrl, null, null);
        assertThat(iconGet.statusCode()).isEqualTo(200);
        assertThat(iconGet.body()).contains("PNG");
        HttpResponse<String> badIcon = uploadBytes("/api/v1/agent-profiles/icon", "bad.png",
                "image/png", "not-an-image".getBytes(StandardCharsets.UTF_8), adminToken);
        assertThat(badIcon.statusCode()).isEqualTo(400);

        // 2. 槽位列表与切换绑定
        responderProvider();
        HttpResponse<String> slots = send("GET", "/api/v1/slots", null, adminToken);
        assertThat(slots.statusCode()).isEqualTo(200);
        JsonNode slotList = JSON.readTree(slots.body());
        assertThat(slotList.toString()).contains("MODEL_PROVIDER").contains("builtin-llm-openai").contains("TOOL_PROVIDER")
                .contains("CONTEXT").contains("CHANNEL").contains("TRIGGER").contains("EXECUTOR")
                .contains("POLICY").contains("IDENTITY").contains("EXTENSION_SOURCE")
                .contains("TELEMETRY").contains("UI").contains("Harness 执行引擎");
        HttpResponse<String> bound = send("PUT", "/api/v1/slots/MODEL_PROVIDER/binding",
                Map.of("extensionId", "alt-model"), adminToken);
        assertThat(bound.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(bound.body()).toString()).contains("alt-model");
        HttpResponse<String> restored = send("PUT", "/api/v1/slots/MODEL_PROVIDER/binding",
                Map.of("extensionId", "builtin-llm-openai"), adminToken);
        assertThat(restored.statusCode()).isEqualTo(200);

        // 3. Agent CRUD + 技能组合 + Agent 模板市场
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("name", "测试助手");
        profile.put("description", "集成测试助手");
        profile.put("systemPrompt", "你是测试助手");
        profile.put("icon", "🧪");
        profile.put("category", "财务");
        profile.put("skillKeys", List.of("excel-reconcile"));
        profile.put("isDefault", true);
        HttpResponse<String> createdProfile = send("POST", "/api/v1/agent-profiles", profile, adminToken);
        assertThat(createdProfile.statusCode()).isEqualTo(200);
        JsonNode createdProfileJson = JSON.readTree(createdProfile.body());
        long profileId = createdProfileJson.get("id").asLong();
        assertThat(createdProfileJson.get("icon").asText()).isEqualTo("🧪");
        assertThat(createdProfileJson.get("category").asText()).isEqualTo("财务");
        assertThat(createdProfileJson.path("skillKeys").toString()).contains("excel-reconcile");
        try {
            Map<String, Object> profilePatch = new LinkedHashMap<>();
            profilePatch.put("name", "测试助手-改");
            profilePatch.put("skillKeys", List.of("excel-reconcile", "meeting-minutes"));
            HttpResponse<String> patchedProfile = send("PATCH", "/api/v1/agent-profiles/" + profileId,
                    profilePatch, adminToken);
            assertThat(patchedProfile.statusCode()).isEqualTo(200);
            JsonNode patchedProfileJson = JSON.readTree(patchedProfile.body());
            assertThat(patchedProfileJson.get("name").asText()).isEqualTo("测试助手-改");
            assertThat(patchedProfileJson.path("skillKeys").toString())
                    .contains("excel-reconcile").contains("meeting-minutes");
            HttpResponse<String> profiles = send("GET", "/api/v1/agent-profiles?page=1&size=50", null, adminToken);
            JsonNode profilePage = JSON.readTree(profiles.body());
            assertThat(profilePage.path("total").asLong()).isGreaterThanOrEqualTo(1);
            assertThat(profilePage.path("items").toString()).contains("测试助手-改");

            HttpResponse<String> agentTemplates = send("GET", "/api/v1/agent-profiles/templates", null, adminToken);
            assertThat(agentTemplates.statusCode()).isEqualTo(200);
            assertThat(agentTemplates.body()).contains("excel-reconciler").contains("通用办公助手");
            jdbcTemplate.update("DELETE FROM agent_profiles WHERE workspace_id = 1 AND name = ?", "通用办公助手");
            HttpResponse<String> templateInstalled = send(
                    "POST", "/api/v1/agent-profiles/templates/office-assistant/install", null, adminToken);
            assertThat(templateInstalled.statusCode()).isEqualTo(200);
            long templateAgentId = JSON.readTree(templateInstalled.body()).get("id").asLong();
            try {
                assertThat(templateInstalled.body()).contains("通用办公助手").contains("🤖");
            } finally {
                assertThat(send("DELETE", "/api/v1/agent-profiles/" + templateAgentId, null, adminToken).statusCode())
                        .isEqualTo(204);
            }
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
        llm.put("contextWindow", 1000000);
        llm.put("apiKey", "sk-secret-integration-test");
        llm.put("isDefault", false);
        HttpResponse<String> createdLlm = send("POST", "/api/v1/llm-profiles", llm, adminToken);
        assertThat(createdLlm.statusCode()).isEqualTo(200);
        long llmId = JSON.readTree(createdLlm.body()).get("id").asLong();
        try {
            assertThat(createdLlm.body()).doesNotContain("sk-secret-integration-test");
            assertThat(JSON.readTree(createdLlm.body()).get("hasApiKey").asBoolean()).isTrue();
            assertThat(JSON.readTree(createdLlm.body()).get("contextWindow").asInt()).isEqualTo(1000000);
            String stored = jdbcTemplate.queryForObject(
                    "SELECT api_key_enc FROM llm_profiles WHERE id = ?", String.class, llmId);
            assertThat(stored).startsWith("enc:v1:");
            HttpResponse<String> updatedLlm = send("PATCH", "/api/v1/llm-profiles/" + llmId,
                    Map.of("model", "stub-model-2", "contextWindow", 200000), adminToken);
            assertThat(updatedLlm.statusCode()).isEqualTo(200);
            assertThat(JSON.readTree(updatedLlm.body()).get("model").asText()).isEqualTo("stub-model-2");
            assertThat(JSON.readTree(updatedLlm.body()).get("contextWindow").asInt()).isEqualTo(200000);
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
            HttpResponse<String> memberAgents = send("GET", "/api/v1/agents", null, memberToken);
            assertThat(memberAgents.statusCode()).isEqualTo(200);
            assertThat(JSON.readTree(memberAgents.body()).isArray()).isTrue();
            HttpResponse<String> memberIconUpload = send("POST", "/api/v1/agent-profiles/icon", null, memberToken);
            assertThat(memberIconUpload.statusCode()).isEqualTo(403);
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

        // 5.1 自定义技能 CRUD、技能模板市场，并合入工作台技能列表
        Map<String, Object> skillInput = new LinkedHashMap<>();
        skillInput.put("key", "e2e-skill");
        skillInput.put("name", "端到端技能");
        skillInput.put("description", "集成测试技能");
        skillInput.put("promptMd", "按步骤处理用户请求");
        HttpResponse<String> createdSkill = send("POST", "/api/v1/admin/skills", skillInput, adminToken);
        assertThat(createdSkill.statusCode()).isEqualTo(200);
        long skillId = JSON.readTree(createdSkill.body()).get("id").asLong();
        try {
            HttpResponse<String> skillPageResp = send("GET", "/api/v1/admin/skills?page=1&size=50", null, adminToken);
            assertThat(skillPageResp.statusCode()).isEqualTo(200);
            JsonNode skillPage = JSON.readTree(skillPageResp.body());
            assertThat(skillPage.path("total").asLong()).isGreaterThanOrEqualTo(2);
            assertThat(skillPage.path("items").toString()).contains("e2e-skill");
            HttpResponse<String> chatSkills = send("GET", "/api/v1/skills", null, adminToken);
            assertThat(chatSkills.body()).contains("e2e-skill");
            HttpResponse<String> patchedSkill = send("PATCH", "/api/v1/admin/skills/" + skillId,
                    Map.of("name", "端到端技能-改"), adminToken);
            assertThat(patchedSkill.statusCode()).isEqualTo(200);
            assertThat(patchedSkill.body()).contains("端到端技能-改");

            HttpResponse<String> skillTemplates = send("GET", "/api/v1/admin/skills/templates", null, adminToken);
            assertThat(skillTemplates.statusCode()).isEqualTo(200);
            assertThat(skillTemplates.body()).contains("meeting-minutes").contains("会议纪要整理");
            jdbcTemplate.update("DELETE FROM skills WHERE workspace_id = 1 AND skill_key = ?", "meeting-minutes");
            HttpResponse<String> skillInstalled = send(
                    "POST", "/api/v1/admin/skills/templates/meeting-minutes/install", null, adminToken);
            assertThat(skillInstalled.statusCode()).isEqualTo(200);
            long installedSkillId = JSON.readTree(skillInstalled.body()).get("id").asLong();
            try {
                assertThat(skillInstalled.body()).contains("meeting-minutes");
            } finally {
                assertThat(send("DELETE", "/api/v1/admin/skills/" + installedSkillId, null, adminToken).statusCode())
                        .isEqualTo(204);
            }
        } finally {
            HttpResponse<String> deletedSkill = send("DELETE", "/api/v1/admin/skills/" + skillId, null, adminToken);
            assertThat(deletedSkill.statusCode()).isEqualTo(204);
        }

        // 5.2 用量统计
        HttpResponse<String> usagePageResp = send("GET", "/api/v1/admin/usage?page=1&size=10", null, adminToken);
        assertThat(usagePageResp.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(usagePageResp.body()).path("items").isArray()).isTrue();
        HttpResponse<String> summaryResp = send("GET", "/api/v1/admin/usage/summary", null, adminToken);
        assertThat(summaryResp.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(summaryResp.body()).path("requests").asLong()).isGreaterThanOrEqualTo(0);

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
        assertThat(logItems).contains("agent.create").contains("admin");
        HttpResponse<String> loginLogs = send(
                "GET", "/api/v1/admin/audit-logs?page=1&size=10&action=auth.login", null, adminToken);
        assertThat(loginLogs.statusCode()).isEqualTo(200);
        assertThat(loginLogs.body()).contains("auth.login");
        HttpResponse<String> filteredLogs = send(
                "GET", "/api/v1/admin/audit-logs?page=1&size=10&action=extension.update", null, adminToken);
        JsonNode filteredPage = JSON.readTree(filteredLogs.body());
        assertThat(filteredPage.path("items").size()).isGreaterThan(0);
        assertThat(filteredPage.path("items").toString()).contains("extension.update");
        HttpResponse<String> failedLoginLogs = send(
                "GET", "/api/v1/admin/audit-logs?page=1&size=10&action=auth.login.failed", null, adminToken);
        assertThat(failedLoginLogs.statusCode()).isEqualTo(200);
        assertThat(failedLoginLogs.body()).contains("auth.login.failed").contains("\"success\":false")
                .doesNotContain("wrong-password-123");
        HttpResponse<String> agentUpdateLogs = send(
                "GET", "/api/v1/admin/audit-logs?page=1&size=10&action=agent.update", null, adminToken);
        assertThat(agentUpdateLogs.statusCode()).isEqualTo(200);
        assertThat(agentUpdateLogs.body()).contains("requestJson").contains("changesJson")
                .contains("before").contains("after").contains("测试助手-改");
        HttpResponse<String> configUpdateLogs = send(
                "GET", "/api/v1/admin/audit-logs?page=1&size=10&action=extension.config.update", null, adminToken);
        assertThat(configUpdateLogs.statusCode()).isEqualTo(200);
        assertThat(configUpdateLogs.body()).contains("requestJson").contains("changesJson")
                .doesNotContain("cfg-secret-token").contains("******");
        HttpResponse<String> logoutResp = send("POST", "/api/v1/auth/logout", Map.of(), adminToken);
        assertThat(logoutResp.statusCode()).isEqualTo(204);
        assertThat(send("GET", "/api/v1/auth/me", null, adminToken).statusCode()).isEqualTo(401);
        String freshAdminToken = login("admin", "plugento-dev");
        HttpResponse<String> logoutLogs = send(
                "GET", "/api/v1/admin/audit-logs?page=1&size=10&action=auth.logout", null, freshAdminToken);
        assertThat(logoutLogs.statusCode()).isEqualTo(200);
        assertThat(logoutLogs.body()).contains("auth.logout");
        HttpResponse<String> onePerPage = send("GET", "/api/v1/admin/audit-logs?page=1&size=1", null, freshAdminToken);
        assertThat(JSON.readTree(onePerPage.body()).path("items").size()).isEqualTo(1);
    }

    private byte[] buildTestPluginZip(String version) throws Exception {
        String manifest = """
                {
                  "apiVersion": "plugento/v1",
                  "id": "test-zip-plugin",
                  "name": "ZIP 测试插件",
                  "version": "%s",
                  "kind": "ui",
                  "description": "zip 安装测试（无 runtime 的 UI 扩展）",
                  "trustLevel": "community",
                  "skills": []
                }
                """.formatted(version);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("plugin.json"));
            zip.write(manifest.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return out.toByteArray();
    }

    private HttpResponse<String> uploadZip(byte[] zipBytes, String fileName, String token) throws Exception {
        return uploadBytes("/api/v1/extensions/install", fileName, "application/zip", zipBytes, token);
    }

    private HttpResponse<String> uploadBytes(String path, String fileName, String contentType,
            byte[] bytes, String token) throws Exception {
        String boundary = "----plugento-" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + fileName + "\"\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(bytes);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .timeout(Duration.ofSeconds(30))
                .header("Cookie", token)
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
        String setCookie = response.headers().firstValue("Set-Cookie").orElseThrow();
        assertThat(setCookie).contains("HttpOnly").contains("SameSite=Lax");
        assertThat(response.body()).doesNotContain("accessToken").doesNotContain("refreshToken");
        return setCookie.split(";", 2)[0];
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
            builder.header("Cookie", token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }
}
