package io.github.xiaou61.plugento.kernel.api.external;

import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import java.util.List;

/** 一次外部 Agent 运行的输入：会话历史、附件（宿主文件路径）与运行标识。 */
public record ExternalRunRequest(
        long workspaceId,
        long sessionId,
        long runId,
        long runtimeId,
        List<ChatMessage> history,
        List<Attachment> attachments) {

    public record Attachment(String name, String path) {}

    public ExternalRunRequest {
        history = history == null ? List.of() : List.copyOf(history);
        attachments = attachments == null ? List.of() : List.copyOf(attachments);
    }
}
