package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.common.util.AuditChanges;
import io.github.xiaou61.plugento.kernel.api.admin.LlmProfileApi;
import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import io.github.xiaou61.plugento.kernel.persistence.LlmProfileMapper;
import io.github.xiaou61.plugento.kernel.persistence.LlmProfileRow;
import io.github.xiaou61.plugento.kernel.security.SecretBox;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LlmProfileService implements LlmProfileApi {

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
        String apiKeyEnc = input != null && !isBlank(input.apiKey()) ? secretBox.encrypt(input.apiKey()) : null;
        boolean isDefault = input != null && input.isDefault() != null
                ? input.isDefault() : Boolean.TRUE.equals(existing.isDefault);
        boolean enabled = input != null && input.enabled() != null
                ? input.enabled() : !Boolean.FALSE.equals(existing.enabled);
        if (isDefault) {
            mapper.clearDefault(workspaceId);
        }
        Instant now = Instant.now();
        mapper.update(id, workspaceId, name, providerKind, baseUrl, model, apiKeyEnc, isDefault, enabled, now);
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

    private static Map<String, Object> snapshot(LlmProfileRow row) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", row.name);
        map.put("providerKind", row.providerKind);
        map.put("baseUrl", row.baseUrl);
        map.put("model", row.model);
        map.put("hasApiKey", row.apiKeyEnc != null && !row.apiKeyEnc.isBlank());
        map.put("isDefault", Boolean.TRUE.equals(row.isDefault));
        map.put("enabled", Boolean.TRUE.equals(row.enabled));
        return map;
    }

    private LlmProfileView toView(LlmProfileRow row) {
        return new LlmProfileView(row.id, row.name, row.providerKind, row.baseUrl, row.model,
                Boolean.TRUE.equals(row.isDefault), Boolean.TRUE.equals(row.enabled),
                row.apiKeyEnc != null && !row.apiKeyEnc.isBlank());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
