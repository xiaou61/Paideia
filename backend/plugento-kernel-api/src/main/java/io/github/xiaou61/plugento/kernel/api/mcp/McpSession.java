package io.github.xiaou61.plugento.kernel.api.mcp;

import java.util.List;

/** 与一个 MCP 插件进程的连接会话（McpHost 槽位产出）。 */
public interface McpSession extends AutoCloseable {

    List<McpToolDefinition> listTools();

    McpCallResult callTool(String toolName, String argumentsJson);

    boolean isAlive();

    @Override
    void close();
}
