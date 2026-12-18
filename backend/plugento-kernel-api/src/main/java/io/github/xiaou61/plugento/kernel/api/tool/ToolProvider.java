package io.github.xiaou61.plugento.kernel.api.tool;

import io.github.xiaou61.plugento.kernel.api.core.ToolDescriptor;
import io.github.xiaou61.plugento.kernel.api.core.ToolResult;
import java.util.List;

/** 工具提供者槽位契约：MCP、原生 SDK 工具、OpenAPI 工具都实现它。 */
public interface ToolProvider {

    List<ToolDescriptor> listTools();

    ToolResult invoke(String toolName, String argumentsJson);
}
