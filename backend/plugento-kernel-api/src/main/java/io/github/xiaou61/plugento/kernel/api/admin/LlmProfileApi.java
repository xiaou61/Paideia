package io.github.xiaou61.plugento.kernel.api.admin;

import java.util.List;

public interface LlmProfileApi {

    record LlmProfileView(long id, String name, String providerKind, String baseUrl, String model,
            boolean isDefault, boolean enabled, boolean hasApiKey) {}

    record LlmProfileInput(String name, String providerKind, String baseUrl, String model,
            String apiKey, Boolean isDefault, Boolean enabled) {}

    List<LlmProfileView> list(long workspaceId);

    LlmProfileView create(long workspaceId, LlmProfileInput input);

    LlmProfileView update(long workspaceId, long id, LlmProfileInput input);

    void delete(long workspaceId, long id);
}
