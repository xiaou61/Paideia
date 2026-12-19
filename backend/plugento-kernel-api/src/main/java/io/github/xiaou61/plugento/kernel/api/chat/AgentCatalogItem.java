package io.github.xiaou61.plugento.kernel.api.chat;

import java.util.List;

/** 工作台 Agent 目录项：统一表示自建 Agent（NATIVE）与外部 Agent（EXTERNAL）。 */
public record AgentCatalogItem(
        long id,
        String kind,
        Long runtimeId,
        String runtimeKey,
        String name,
        String description,
        String systemPrompt,
        Long modelProfileId,
        boolean isDefault,
        boolean enabled,
        String icon,
        String category,
        List<String> skillKeys,
        String protocol,
        String permissionMode,
        String sandboxMode) {

    public AgentCatalogItem {
        skillKeys = skillKeys == null ? List.of() : List.copyOf(skillKeys);
    }
}
