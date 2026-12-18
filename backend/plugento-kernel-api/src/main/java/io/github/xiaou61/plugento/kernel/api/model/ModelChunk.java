package io.github.xiaou61.plugento.kernel.api.model;

import io.github.xiaou61.plugento.kernel.api.core.ToolCall;
import java.util.List;

/** 流式模型输出片段：文本增量与 / 或一次性的 tool_calls，最后一片 done=true 并带用量。 */
public record ModelChunk(
        String textDelta,
        List<ToolCall> toolCalls,
        boolean done,
        Integer promptTokens,
        Integer completionTokens) {

    public ModelChunk {
        textDelta = textDelta == null ? "" : textDelta;
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }
}
