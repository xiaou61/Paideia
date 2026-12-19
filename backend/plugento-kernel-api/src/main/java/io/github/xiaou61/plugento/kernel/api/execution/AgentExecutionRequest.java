package io.github.xiaou61.plugento.kernel.api.execution;

import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import java.util.List;

/** 一次非内核默认执行体（外部 Agent 等）的运行输入：绑定信息、会话历史与附件宿主路径。 */
public record AgentExecutionRequest(
        long workspaceId,
        long sessionId,
        long runId,
        String kind,
        long refId,
        List<ChatMessage> history,
        List<Attachment> attachments) {

    public record Attachment(String name, String path) {}

    public AgentExecutionRequest {
        history = history == null ? List.of() : List.copyOf(history);
        attachments = attachments == null ? List.of() : List.copyOf(attachments);
    }
}
