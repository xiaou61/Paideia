package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.kernel.api.model.ModelChunk;
import io.github.xiaou61.plugento.kernel.api.model.ModelEndpoint;
import io.github.xiaou61.plugento.kernel.api.model.ModelGateway;
import io.github.xiaou61.plugento.kernel.api.model.ModelProvider;
import io.github.xiaou61.plugento.kernel.api.model.ModelRequest;
import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import io.github.xiaou61.plugento.kernel.persistence.LlmProfileMapper;
import io.github.xiaou61.plugento.kernel.persistence.LlmProfileRow;
import io.github.xiaou61.plugento.kernel.persistence.UsageRecordMapper;
import io.github.xiaou61.plugento.kernel.security.SecretBox;
import io.github.xiaou61.plugento.kernel.slot.SlotRegistry;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 模型网关：按 Profile 解析连接信息、取 ModelProvider 槽位、记录 token 用量。
 * Profile 来源优先级：请求指定的 llm_profiles → 工作区默认 Profile → 环境变量兜底（本地/调试）。
 */
@Service
public class ModelGatewayImpl implements ModelGateway {

    private record ResolvedProfile(String providerKind, String baseUrl, String model, String apiKey) {}

    private final SlotRegistry slotRegistry;
    private final LlmProfileMapper profileMapper;
    private final UsageRecordMapper usageRecordMapper;
    private final SecretBox secretBox;
    private final String fallbackBaseUrl;
    private final String fallbackModel;
    private final String fallbackApiKey;

    public ModelGatewayImpl(SlotRegistry slotRegistry,
            LlmProfileMapper profileMapper,
            UsageRecordMapper usageRecordMapper,
            SecretBox secretBox,
            @Value("${plugento.llm.default.base-url:}") String fallbackBaseUrl,
            @Value("${plugento.llm.default.model:}") String fallbackModel,
            @Value("${plugento.llm.default.api-key:}") String fallbackApiKey) {
        this.slotRegistry = slotRegistry;
        this.profileMapper = profileMapper;
        this.usageRecordMapper = usageRecordMapper;
        this.secretBox = secretBox;
        this.fallbackBaseUrl = fallbackBaseUrl;
        this.fallbackModel = fallbackModel;
        this.fallbackApiKey = fallbackApiKey;
    }

    @Override
    public void stream(ModelRequest request, Consumer<ModelChunk> onChunk) {
        ResolvedProfile profile = resolve(request);
        ModelProvider provider = slotRegistry.get(SlotType.MODEL_PROVIDER, ModelProvider.class);
        AtomicInteger promptTokens = new AtomicInteger();
        AtomicInteger completionTokens = new AtomicInteger();
        long started = System.currentTimeMillis();
        provider.stream(request,
                new ModelEndpoint(profile.providerKind(), profile.baseUrl(), profile.model(), profile.apiKey()),
                chunk -> {
                    if (chunk.promptTokens() != null) {
                        promptTokens.set(chunk.promptTokens());
                    }
                    if (chunk.completionTokens() != null) {
                        completionTokens.set(chunk.completionTokens());
                    }
                    onChunk.accept(chunk);
                });
        long latencyMs = System.currentTimeMillis() - started;
        Long workspaceId = parseLong(request.workspaceId());
        Long runId = parseLong(request.runId());
        if (workspaceId != null && runId != null) {
            usageRecordMapper.insert(workspaceId, runId, profile.model(), promptTokens.get(),
                    completionTokens.get(), latencyMs, Instant.now());
        }
    }

    private ResolvedProfile resolve(ModelRequest request) {
        LlmProfileRow profile = null;
        if (request.modelProfileId() != null && !request.modelProfileId().isBlank()) {
            Long id = parseLong(request.modelProfileId());
            if (id == null) {
                throw new IllegalStateException("模型 Profile 不存在：" + request.modelProfileId());
            }
            profile = profileMapper.findById(id)
                    .orElseThrow(() -> new IllegalStateException("模型 Profile 不存在：" + id));
        } else {
            Long workspaceId = parseLong(request.workspaceId());
            if (workspaceId != null) {
                profile = profileMapper.findDefaultByWorkspace(workspaceId).orElse(null);
            }
        }
        if (profile != null) {
            String apiKey = profile.apiKeyEnc == null || profile.apiKeyEnc.isBlank()
                    ? ""
                    : secretBox.decrypt(profile.apiKeyEnc);
            return new ResolvedProfile(
                    profile.providerKind == null ? "openai" : profile.providerKind,
                    profile.baseUrl,
                    profile.model,
                    apiKey);
        }
        if (!fallbackBaseUrl.isBlank() && !fallbackModel.isBlank()) {
            return new ResolvedProfile("openai", fallbackBaseUrl, fallbackModel, fallbackApiKey == null ? "" : fallbackApiKey);
        }
        throw new IllegalStateException(
                "模型尚未配置：请在 llm_profiles 配置默认模型，或设置 PLUGENTO_LLM_BASE_URL / PLUGENTO_LLM_MODEL / PLUGENTO_LLM_API_KEY");
    }

    private static Long parseLong(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
