package io.github.xiaou61.plugento.kernel.api.model;

import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import io.github.xiaou61.plugento.kernel.api.core.ToolDescriptor;
import java.util.List;

/** 模型请求（已由内核完成上下文拼装；Profile 由 ModelGateway 解析）。 */
public record ModelRequest(
        String modelProfileId,
        String workspaceId,
        String runId,
        List<ChatMessage> messages,
        List<ToolDescriptor> tools) {

    public ModelRequest {
        messages = messages == null ? List.of() : List.copyOf(messages);
        tools = tools == null ? List.of() : List.copyOf(tools);
    }
}
