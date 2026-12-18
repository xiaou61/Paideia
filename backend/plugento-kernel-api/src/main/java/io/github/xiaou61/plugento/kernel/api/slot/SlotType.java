package io.github.xiaou61.plugento.kernel.api.slot;

/** 能力槽位类型。槽位契约定义在 {@code plugento-kernel-api}，默认实现只是第一个可替换实现。 */
public enum SlotType {
    HARNESS,
    MCP_HOST,
    TOOL_PROVIDER,
    MODEL_PROVIDER,
    CONTEXT,
    CHANNEL,
    TRIGGER,
    EXECUTOR,
    FILE_STORAGE,
    POLICY,
    IDENTITY,
    EXTENSION_SOURCE,
    TELEMETRY,
    UI
}
