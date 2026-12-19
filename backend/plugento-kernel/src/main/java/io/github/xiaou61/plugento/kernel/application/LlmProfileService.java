package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.common.util.AuditChanges;
import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.common.util.Texts;
import io.github.xiaou61.plugento.kernel.api.admin.LlmProfileApi;
import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import io.github.xiaou61.plugento.kernel.persistence.LlmProfileMapper;
import io.github.xiaou61.plugento.kernel.persistence.LlmProfileRow;
import io.github.xiaou61.plugento.kernel.security.SecretBox;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LlmProfileService implements LlmProfileApi {

    private static final int DEFAULT_CONTEXT_WINDOW = 128000;
    private static final int MIN_CONTEXT_WINDOW = 1024;
    private static final int MAX_CONTEXT_WINDOW = 10_000_000;

    private final LlmProfileMapper mapper;
    private final SecretBox secretBox;

    public LlmProfileService(LlmProfileMapper mapper, SecretBox secretBox) {
        this.mapper = mapper;
        this.secretBox = secretBox;
    }

    @Override
    public PageResult<LlmProfileView> list(long workspaceId, PageQuery query) {
        long total = mapper.countByWorkspace(workspaceId);
        List<LlmProfileView> items = mapper.listPageByWorkspace(workspaceId, query.size(), query.offset())
                .stream().map(this::toView).toList();
        return PageResult.of(items, total, query);
    }

    @Override
    @Transactional
    public LlmProfileView create(long workspaceId, LlmProfileInput input) {
        if (input == null || isBlank(input.name()) || isBlank(input.baseUrl()) || isBlank(input.model())) {
            throw new IllegalArgumentException("模型 Profile 需要 name / baseUrl / model");
        }
        boolean isDefault = Boolean.TRUE.equals(input.isDefault());
        if (isDefault) {
            mapper.clearDefault(workspaceId);
        }
        Instant now = Instant.now();
        LlmProfileRow row = new LlmProfileRow();
        row.workspaceId = workspaceId;
        row.name = input.name().trim();
        row.providerKind = isBlank(input.providerKind()) ? "openai" : input.providerKind().trim();
        row.baseUrl = input.baseUrl().trim();
        row.model = input.model().trim();
        row.contextWindow = normalizeContextWindow(input.contextWindow(), DEFAULT_CONTEXT_WINDOW);
        row.apiKeyEnc = isBlank(input.apiKey()) ? null : secretBox.encrypt(input.apiKey());
        row.isDefault = isDefault;
        row.enabled = input.enabled() == null || input.enabled();
        row.createdAt = now;
        row.updatedAt = now;
        mapper.insert(row);
        AuditChanges.record(null, snapshot(row));
        return toView(row);
    }

    @Override
    @Transactional
    public LlmProfileView update(long workspaceId, long id, LlmProfileInput input) {
        LlmProfileRow existing = mapper.findByIdAndWorkspace(id, workspaceId)
                .orElseThrow(() -> new NotFoundException("模型 Profile 不存在"));
        Map<String, Object> before = snapshot(existing);
        String name = input != null && !isBlank(input.name()) ? input.name().trim() : existing.name;
        String providerKind = input != null && !isBlank(input.providerKind())
                ? input.providerKind().trim() : existing.providerKind;
        String baseUrl = input != null && !isBlank(input.baseUrl()) ? input.baseUrl().trim() : existing.baseUrl;
        String model = input != null && !isBlank(input.model()) ? input.model().trim() : existing.model;
        int contextWindow = normalizeContextWindow(input != null ? input.contextWindow() : null,
                existing.contextWindow != null ? existing.contextWindow : DEFAULT_CONTEXT_WINDOW);
        String apiKeyEnc = input != null && !isBlank(input.apiKey()) ? secretBox.encrypt(input.apiKey()) : null;
        boolean isDefault = input != null && input.isDefault() != null
                ? input.isDefault() : Boolean.TRUE.equals(existing.isDefault);
        boolean enabled = input != null && input.enabled() != null
                ? input.enabled() : !Boolean.FALSE.equals(existing.enabled);
        if (isDefault) {
            mapper.clearDefault(workspaceId);
        }
        Instant now = Instant.now();
        mapper.update(id, workspaceId, name, providerKind, baseUrl, model, contextWindow, apiKeyEnc, isDefault, enabled, now);
        LlmProfileRow updated = mapper.findByIdAndWorkspace(id, workspaceId).orElse(existing);
        AuditChanges.record(before, snapshot(updated));
        return toView(updated);
    }

    @Override
    public void delete(long workspaceId, long id) {
        LlmProfileRow existing = mapper.findByIdAndWorkspace(id, workspaceId)
                .orElseThrow(() -> new NotFoundException("模型 Profile 不存在"));
        Map<String, Object> before = snapshot(existing);
        if (mapper.delete(id, workspaceId) == 0) {
            throw new NotFoundException("模型 Profile 不存在");
        }
        AuditChanges.record(before, null);
    }

    @Override
    public List<String> fetchModels(long workspaceId, ModelListRequest request) {
        if (request == null || isBlank(request.baseUrl())) {
            throw new IllegalArgumentException("请先填写 Base URL");
        }
        if (isBlank(request.apiKey())) {
            throw new IllegalArgumentException("请先填写 API Key");
        }
        String base = request.baseUrl().trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (!base.startsWith("http://") && !base.startsWith("https://")) {
            throw new IllegalArgumentException("Base URL 需以 http:// 或 https:// 开头");
        }
        String url = base.endsWith("/models") ? base : base + "/models";
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bearer " + request.apiKey().trim())
                    .header("Accept", "application/json")
                    .GET().build();
            HttpResponse<String> response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalArgumentException("获取模型列表失败：HTTP " + response.statusCode()
                        + " " + Texts.truncate(response.body(), 200));
            }
            JsonNode root = Json.mapper().readTree(response.body());
            JsonNode array = root != null && root.path("data").isArray() ? root.path("data")
                    : root != null && root.path("models").isArray() ? root.path("models") : null;
            Set<String> seen = new LinkedHashSet<>();
            List<String> out = new ArrayList<>();
            if (array != null) {
                for (JsonNode item : array) {
                    String id = item.isTextual() ? item.asText()
                            : item.path("id").asText(item.path("name").asText(""));
                    if (id != null && !id.isBlank() && seen.add(id)) {
                        out.add(id);
                    }
                }
            }
            out.sort(String.CASE_INSENSITIVE_ORDER);
            return out;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("获取模型列表被中断");
        } catch (Exception e) {
            throw new IllegalArgumentException("无法获取模型列表：" + e.getMessage());
        }
    }

    private static Map<String, Object> snapshot(LlmProfileRow row) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", row.name);
        map.put("providerKind", row.providerKind);
        map.put("baseUrl", row.baseUrl);
        map.put("model", row.model);
        map.put("contextWindow", row.contextWindow);
        map.put("hasApiKey", row.apiKeyEnc != null && !row.apiKeyEnc.isBlank());
        map.put("isDefault", Boolean.TRUE.equals(row.isDefault));
        map.put("enabled", Boolean.TRUE.equals(row.enabled));
        return map;
    }

    private LlmProfileView toView(LlmProfileRow row) {
        return new LlmProfileView(row.id, row.name, row.providerKind, row.baseUrl, row.model,
                row.contextWindow == null ? DEFAULT_CONTEXT_WINDOW : row.contextWindow,
                Boolean.TRUE.equals(row.isDefault), Boolean.TRUE.equals(row.enabled),
                row.apiKeyEnc != null && !row.apiKeyEnc.isBlank());
    }

    private static int normalizeContextWindow(Integer value, int fallback) {
        if (value == null) {
            return fallback;
        }
        if (value < MIN_CONTEXT_WINDOW || value > MAX_CONTEXT_WINDOW) {
            throw new IllegalArgumentException(
                    "上下文窗口需在 " + MIN_CONTEXT_WINDOW + " 到 " + MAX_CONTEXT_WINDOW + " tokens 之间");
        }
        return value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
