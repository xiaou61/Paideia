package io.github.xiaou61.plugento.kernel.api.admin;

import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.util.List;

public interface LlmProfileApi {

    record LlmProfileView(long id, String name, String providerKind, String baseUrl, String model,
            int contextWindow, boolean isDefault, boolean enabled, boolean hasApiKey) {}

    record LlmProfileInput(String name, String providerKind, String baseUrl, String model,
            Integer contextWindow, String apiKey, Boolean isDefault, Boolean enabled) {}

    /** 从未保存的模型配置表单拉取模型列表（baseUrl + apiKey 不落库）。 */
    record ModelListRequest(String baseUrl, String apiKey) {}

    PageResult<LlmProfileView> list(long workspaceId, PageQuery query);

    LlmProfileView create(long workspaceId, LlmProfileInput input);

    LlmProfileView update(long workspaceId, long id, LlmProfileInput input);

    void delete(long workspaceId, long id);

    List<String> fetchModels(long workspaceId, ModelListRequest request);
}
