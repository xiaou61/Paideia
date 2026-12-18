package io.github.xiaou61.plugento.kernel.api.core;

import java.util.List;

/**
 * 会话消息。role 约定：system / user / assistant / tool。
 * assistant 带工具调用时用 {@code toolCalls}；tool 结果消息用 {@code toolCallId} 关联。
 */
public record ChatMessage(String role, String content, List<ToolCall> toolCalls, String toolCallId) {

    public ChatMessage(String role, String content) {
        this(role, content, List.of(), null);
    }

    public ChatMessage {
        content = content == null ? "" : content;
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }
}
