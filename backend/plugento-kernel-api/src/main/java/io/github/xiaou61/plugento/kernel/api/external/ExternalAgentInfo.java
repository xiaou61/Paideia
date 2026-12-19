package io.github.xiaou61.plugento.kernel.api.external;

/** 工作台可见的外部 Agent 连接器信息（不暴露命令、环境变量与密钥）。 */
public record ExternalAgentInfo(
        long runtimeId,
        String runtimeKey,
        String name,
        String icon,
        String category,
        String description,
        String protocol,
        String permissionMode,
        String sandboxMode) {}
