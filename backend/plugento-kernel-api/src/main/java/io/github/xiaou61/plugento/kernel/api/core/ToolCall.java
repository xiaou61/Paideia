package io.github.xiaou61.plugento.kernel.api.core;

/** 模型请求的一次工具调用。 */
public record ToolCall(String id, String name, String argumentsJson) {}
