package io.github.xiaou61.plugento.kernel.api.mcp;

/** MCP 宿主槽位契约：默认实现使用官方 MCP Java SDK，可替换为第三方 MCP 平台 / 网关。 */
public interface McpHost {

    McpSession connect(McpServerSpec spec);
}
