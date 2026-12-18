package io.github.xiaou61.plugento.kernel.api.mcp;

import java.util.List;

/** MCP 宿主槽位契约：默认实现使用官方 MCP Java SDK，可替换为第三方 MCP 平台 / 网关。 */
public interface McpHost {

    McpSession connect(McpServerSpec spec);

    /** 读取插件最近的运行日志行（默认实现无日志能力）。 */
    default List<String> logs(String extensionId, int limit) {
        return List.of();
    }

    /** 插件是否已有存活会话（默认未知则返回 false）。 */
    default boolean isConnected(String extensionId) {
        return false;
    }
}
