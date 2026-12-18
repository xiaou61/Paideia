package io.github.xiaou61.plugento.kernel.api.mcp;

import io.github.xiaou61.plugento.kernel.api.core.ArtifactRef;
import java.util.List;

public record McpCallResult(String content, boolean error, List<ArtifactRef> artifacts) {

    public McpCallResult {
        content = content == null ? "" : content;
        artifacts = artifacts == null ? List.of() : List.copyOf(artifacts);
    }
}
