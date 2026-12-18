package io.github.xiaou61.plugento.kernel.api.extension;

/** 扩展包类型（对应 plugin.json 的 kind）。 */
public enum ExtensionKind {
    TOOL_PLUGIN,
    HARNESS,
    MCP_HOST,
    MODEL_PROVIDER,
    CONTEXT,
    EXTENSION_SOURCE,
    MEMORY,
    CHANNEL,
    TRIGGER,
    EXECUTOR,
    STORAGE,
    POLICY,
    IDENTITY,
    TELEMETRY,
    UI,
    THEME
}
