package io.github.xiaou61.plugento.kernel.api.mcp;

import java.util.List;
import java.util.Map;

/** 启动一个 MCP 插件进程所需的最小参数。 */
public record McpServerSpec(
        String extensionId,
        String command,
        List<String> args,
        String cwd,
        Map<String, String> env,
        int timeoutSeconds) {

    public McpServerSpec {
        args = args == null ? List.of() : List.copyOf(args);
        env = env == null ? Map.of() : Map.copyOf(env);
        if (timeoutSeconds <= 0) {
            timeoutSeconds = 60;
        }
    }
}
