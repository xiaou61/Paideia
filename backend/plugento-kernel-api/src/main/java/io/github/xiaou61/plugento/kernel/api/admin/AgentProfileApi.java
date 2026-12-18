package io.github.xiaou61.plugento.kernel.api.admin;

import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;

public interface AgentProfileApi {

    record AgentProfileView(long id, String name, String description, String systemPrompt,
            Long modelProfileId, boolean isDefault, boolean enabled) {}

    record AgentProfileInput(String name, String description, String systemPrompt,
            Long modelProfileId, Boolean isDefault, Boolean enabled) {}

    PageResult<AgentProfileView> list(long workspaceId, PageQuery query);

    AgentProfileView create(long workspaceId, AgentProfileInput input);

    AgentProfileView update(long workspaceId, long id, AgentProfileInput input);

    void delete(long workspaceId, long id);
}
