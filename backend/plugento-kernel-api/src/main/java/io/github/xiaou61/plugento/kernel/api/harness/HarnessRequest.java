package io.github.xiaou61.plugento.kernel.api.harness;

import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import io.github.xiaou61.plugento.kernel.api.core.ToolDescriptor;
import io.github.xiaou61.plugento.kernel.api.model.ModelGateway;
import io.github.xiaou61.plugento.kernel.api.tool.ToolGateway;
import java.util.List;

/**
 * 一次 Run 交给 HarnessEngine 的输入。Harness 不直接接触 MCP、模型 SDK 或密钥，
 * 只能经由内核给的 ModelGateway / ToolGateway 回调工作。
 */
public record HarnessRequest(
        String runId,
        String sessionId,
        String workspaceId,
        String systemPrompt,
        String modelProfileId,
        List<ChatMessage> messages,
        List<ToolDescriptor> tools,
        ModelGateway modelGateway,
        ToolGateway toolGateway) {

    public HarnessRequest {
        messages = messages == null ? List.of() : List.copyOf(messages);
        tools = tools == null ? List.of() : List.copyOf(tools);
    }
}
