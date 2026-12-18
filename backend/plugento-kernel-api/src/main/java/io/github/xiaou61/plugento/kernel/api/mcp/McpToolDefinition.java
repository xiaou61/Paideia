package io.github.xiaou61.plugento.kernel.api.mcp;

public record McpToolDefinition(
        String name,
        String description,
        String inputSchemaJson,
        boolean readOnly,
        boolean destructive) {}
