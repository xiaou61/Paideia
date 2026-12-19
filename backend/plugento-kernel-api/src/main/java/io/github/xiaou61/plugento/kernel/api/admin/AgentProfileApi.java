package io.github.xiaou61.plugento.kernel.api.admin;

import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.util.List;

public interface AgentProfileApi {

    record AgentProfileView(long id, String name, String description, String systemPrompt,
            Long modelProfileId, boolean isDefault, boolean enabled, String icon, String category,
            List<String> skillKeys, String runtimeKind) {
        public AgentProfileView {
            skillKeys = skillKeys == null ? List.of() : List.copyOf(skillKeys);
            runtimeKind = runtimeKind == null || runtimeKind.isBlank() ? "NATIVE" : runtimeKind;
        }
    }

    record AgentProfileInput(String name, String description, String systemPrompt,
            Long modelProfileId, Boolean isDefault, Boolean enabled, String icon, String category,
            List<String> skillKeys, String runtimeKind) {}

    record AgentTemplate(String key, String name, String icon, String category, String description,
            String systemPrompt, List<String> skillKeys) {
        public AgentTemplate {
            skillKeys = skillKeys == null ? List.of() : List.copyOf(skillKeys);
        }
    }

    PageResult<AgentProfileView> list(long workspaceId, PageQuery query);

    List<AgentProfileView> listEnabled(long workspaceId);

    List<AgentTemplate> templates();

    AgentProfileView installTemplate(long workspaceId, String templateKey);

    AgentProfileView create(long workspaceId, AgentProfileInput input);

    AgentProfileView update(long workspaceId, long id, AgentProfileInput input);

    void delete(long workspaceId, long id);
}
