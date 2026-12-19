package io.github.xiaou61.plugento.kernel.api.chat;

import java.util.List;

/**
 * 工作台 Agent 目录项。AgentProfile 通过 runtimeKind 选择运行底座：
 * NATIVE 为内置执行（kind=NATIVE），其余底座（kind=EXTERNAL）由可选模块的 AgentExecutionPort 执行。
 */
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
        String sandboxMode,
        String runtimeKind) {

    public AgentCatalogItem {
        skillKeys = skillKeys == null ? List.of() : List.copyOf(skillKeys);
        runtimeKind = runtimeKind == null || runtimeKind.isBlank() ? "NATIVE" : runtimeKind;
    }
}
