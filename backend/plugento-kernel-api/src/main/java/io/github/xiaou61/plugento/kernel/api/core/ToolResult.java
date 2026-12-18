package io.github.xiaou61.plugento.kernel.api.core;

import java.util.List;

/** 工具调用结果：文本 / 结构化内容 + 可选产物声明。 */
public record ToolResult(String toolCallId, String content, boolean error, List<ArtifactRef> artifacts) {

    public ToolResult {
        content = content == null ? "" : content;
        artifacts = artifacts == null ? List.of() : List.copyOf(artifacts);
    }
}
