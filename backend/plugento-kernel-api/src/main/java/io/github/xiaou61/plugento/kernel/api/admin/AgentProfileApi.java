package io.github.xiaou61.plugento.kernel.api.admin;

import java.util.List;

public interface AgentProfileApi {

    record AgentProfileView(long id, String name, String description, String systemPrompt,
            Long modelProfileId, boolean isDefault, boolean enabled) {}

    record AgentProfileInput(String name, String description, String systemPrompt,
            Long modelProfileId, Boolean isDefault, Boolean enabled) {}

    List<AgentProfileView> list(long workspaceId);

    AgentProfileView create(long workspaceId, AgentProfileInput input);

    AgentProfileView update(long workspaceId, long id, AgentProfileInput input);

    void delete(long workspaceId, long id);
}
