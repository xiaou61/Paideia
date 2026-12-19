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
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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

/** Step 2 POC：上传两张表 → 一句话 → 工具调用可见 → 写操作确认 → 拿到差异表并下载。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ExcelReconcilePocTest {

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
    void scriptedModelProvider() {
        slotRegistry.register(SlotType.MODEL_PROVIDER, "test-poc-stub", ModelProvider.class, new ModelProvider() {
            @Override
            public void stream(ModelRequest request, ModelEndpoint endpoint, Consumer<ModelChunk> onChunk) {
                List<ChatMessage> messages = request.messages();
                String system = messages.isEmpty() ? "" : messages.get(0).content();
                List<String> attachmentPaths = new ArrayList<>();
                for (String line : system.split("\n")) {
                    int arrow = line.indexOf(" → ");
                    if (arrow > 0) {
                        attachmentPaths.add(line.substring(arrow + 3).trim());
                    }
                }
                long toolMessages = messages.stream().filter(m -> "tool".equals(m.role())).count();
                if (toolMessages == 0 && attachmentPaths.size() >= 2) {
                    String args = JSON.writeValueAsString(Map.of(
                            "left_path", attachmentPaths.get(0),
                            "right_path", attachmentPaths.get(1),
                            "key_column", "id"));
                    onChunk.accept(new ModelChunk("", List.of(new ToolCall("call_diff", "excel__diff_tables", args)),
                            true, 10, 5));
                } else if (toolMessages == 1 && attachmentPaths.size() >= 2) {
                    String args = JSON.writeValueAsString(Map.of(
                            "left_path", attachmentPaths.get(0),
                            "right_path", attachmentPaths.get(1),
                            "key_column", "id",
                            "output_name", "差异表.xlsx"));
                    onChunk.accept(new ModelChunk("", List.of(new ToolCall("call_write", "excel__write_result", args)),
                            true, 10, 5));
                } else {
                    onChunk.accept(new ModelChunk("对账完成，结果已汇总。", List.of(), false, null, null));
                    onChunk.accept(new ModelChunk("", List.of(), true, 8, 6));
                }
            }
        });
    }

    @Test
    @DisplayName("POC：确认写操作 → 生成差异表 → 下载校验；工具步骤与产出全部留痕")
    void reconcileWithApprovalCreatesArtifact() throws Exception {
        ScenarioResult result = runReconcile(true);
        assertThat(result.events).extracting(e -> e.type)
                .contains("run.started", "tool.started", "tool.finished", "confirmation.required", "artifact.created",
                        "message.done", "run.finished");
        assertThat(result.events.stream().filter(e -> "confirmation.required".equals(e.type)).findFirst())
                .isPresent()
                .get()
                .satisfies(e -> assertThat(e.data.get("toolName").asText()).isEqualTo("excel__write_result"));
        assertThat(result.confirmationStepId).isNotNull();
        assertThat(result.artifactFileId).isNotNull();
        assertThat(result.artifactName).isEqualTo("差异表.xlsx");

        HttpResponse<String> runResp = get("/api/v1/runs/" + result.runId, result.token);
        JsonNode runJson = JSON.readTree(runResp.body());
        assertThat(runJson.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(runJson.get("promptTokens").asInt()).isEqualTo(28);
        assertThat(runJson.get("completionTokens").asInt()).isEqualTo(16);

        HttpResponse<byte[]> download = download("/api/v1/files/" + result.artifactFileId + "/content", result.token);
        assertThat(download.statusCode()).isEqualTo(200);
        assertThat(download.body().length).isGreaterThan(100);
        assertThat(new String(download.body(), 0, 2, StandardCharsets.US_ASCII)).isEqualTo("PK");

        assertThat(TraceTestSupport.awaitQuery(jdbcTemplate,
                "SELECT status FROM trace_spans WHERE run_id = ? AND tool_name = 'excel__diff_tables' LIMIT 1",
                result.runId)).isEqualTo("SUCCESS");
        assertThat(TraceTestSupport.awaitQuery(jdbcTemplate,
                "SELECT status FROM trace_spans WHERE run_id = ? AND tool_name = 'excel__write_result' LIMIT 1",
                result.runId)).isEqualTo("SUCCESS");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT kind FROM files WHERE id = ?", String.class, result.artifactFileId)).isEqualTo("ARTIFACT");

        HttpResponse<String> detail = get("/api/v1/sessions/" + result.sessionId, result.token);
        JsonNode messages = JSON.readTree(detail.body()).get("messages");
        assertThat(messages.size()).isEqualTo(2);
        assertThat(messages.get(1).get("role").asText()).isEqualTo("ASSISTANT");
        assertThat(messages.get(1).get("content").asText()).contains("对账完成");
    }

    @Test
    @DisplayName("POC：拒绝写操作时不生成产物，步骤记为 DENIED")
    void reconcileWithRejectionCreatesNoArtifact() throws Exception {
        ScenarioResult result = runReconcile(false);
        assertThat(result.confirmationStepId).isNotNull();
        assertThat(result.artifactFileId).isNull();
        assertThat(result.events.stream().map(e -> e.type)).doesNotContain("artifact.created");

        HttpResponse<String> runResp = get("/api/v1/runs/" + result.runId, result.token);
        assertThat(JSON.readTree(runResp.body()).get("status").asText()).isEqualTo("COMPLETED");
        assertThat(TraceTestSupport.awaitQuery(jdbcTemplate,
                "SELECT status FROM trace_spans WHERE run_id = ? AND tool_name = 'excel__write_result' LIMIT 1",
                result.runId)).isEqualTo("DENIED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM files WHERE run_id = ? AND kind = 'ARTIFACT'",
                Integer.class, result.runId)).isZero();
    }

    private record SseEvent(String type, JsonNode data) {}

    private static final class ScenarioResult {
        String token;
        long sessionId;
        long runId;
        Long confirmationStepId;
        Long artifactFileId;
        String artifactName;
        final List<SseEvent> events = new ArrayList<>();
    }

    private ScenarioResult runReconcile(boolean approve) throws Exception {
        ScenarioResult result = new ScenarioResult();
        HttpResponse<String> login = postJson("/api/v1/auth/login",
                Map.of("username", "admin", "password", "plugento-dev"), null, null);
        assertThat(login.statusCode()).isEqualTo(200);
        result.token = JSON.readTree(login.body()).get("accessToken").asText();

        HttpResponse<String> created = postJson("/api/v1/sessions", Map.of("title", "POC 对账"), result.token, null);
        assertThat(created.statusCode()).isEqualTo(200);
        result.sessionId = JSON.readTree(created.body()).get("id").asLong();

        byte[] left = "id,amount,name\n1,100,甲\n2,200,乙\n3,300,丙\n".getBytes(StandardCharsets.UTF_8);
        byte[] right = "id,amount,name\n1,100,甲\n2,250,乙\n4,400,丁\n".getBytes(StandardCharsets.UTF_8);
        long leftId = uploadCsv("账面明细.csv", left, result.token);
        long rightId = uploadCsv("银行流水.csv", right, result.token);

        Map<String, Object> runBody = new LinkedHashMap<>();
        runBody.put("content", "帮我按 id 做两表对账，并生成差异表");
        runBody.put("attachmentIds", List.of(leftId, rightId));
        runBody.put("skillKey", "excel-reconcile");
        HttpResponse<String> started = postJson("/api/v1/sessions/" + result.sessionId + "/runs",
                runBody, result.token, null);
        assertThat(started.statusCode()).isEqualTo(200);
        result.runId = JSON.readTree(started.body()).get("id").asLong();

        HttpRequest request = HttpRequest.newBuilder(uri("/api/v1/runs/" + result.runId + "/events?afterSeq=0"))
                .timeout(Duration.ofSeconds(60))
                .header("Authorization", "Bearer " + result.token)
                .GET()
                .build();
        HttpResponse<InputStream> response = http.send(request,
                HttpResponse.BodyHandlers.ofInputStream());
        assertThat(response.statusCode()).isEqualTo(200);
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
            String currentEvent = null;
            String currentData = null;
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    if (currentEvent != null && currentData != null) {
                        JsonNode data = JSON.readTree(currentData);
                        result.events.add(new SseEvent(currentEvent, data));
                        if ("confirmation.required".equals(currentEvent)) {
                            result.confirmationStepId = data.get("stepId").asLong();
                            HttpResponse<String> confirm = postJson(
                                    "/api/v1/runs/" + result.runId + "/confirm",
                                    Map.of("stepId", result.confirmationStepId, "approve", approve),
                                    result.token, null);
                            assertThat(confirm.statusCode()).isEqualTo(204);
                        } else if ("artifact.created".equals(currentEvent)) {
                            result.artifactFileId = data.get("fileId").asLong();
                            result.artifactName = data.get("name").asText();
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
        return result;
    }

    private long uploadCsv(String fileName, byte[] content, String token) throws Exception {
        String boundary = "----plugento-" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + fileName + "\"\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.write("Content-Type: text/csv\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        body.write(content);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(uri("/api/v1/files"))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return JSON.readTree(response.body()).get("id").asLong();
    }

    private HttpResponse<String> postJson(String path, Object body, String token, String bearer)
            throws Exception {
        String effectiveToken = token != null ? token : bearer;
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        if (effectiveToken != null) {
            builder.header("Authorization", "Bearer " + effectiveToken);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<byte[]> download(String path, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }
}
