package io.github.xiaou61.plugento.kernel.tool;

import io.github.xiaou61.plugento.kernel.api.core.ToolDescriptor;
import io.github.xiaou61.plugento.kernel.api.core.ToolResult;
import io.github.xiaou61.plugento.kernel.api.tool.ToolProvider;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * TOOL_PROVIDER 槽位的默认聚合实现：把 ToolRegistry 里登记的所有插件/MCP/原生工具
 * 统一暴露为一个可替换的 ToolProvider，便于通过槽位统一管理工具来源。
 */
@Component
public class AggregateToolProvider implements ToolProvider {

    private final ToolRegistry toolRegistry;

    public AggregateToolProvider(ToolRegistry toolRegistry) {
        this.toolRegistry = toolRegistry;
    }

    @Override
    public List<ToolDescriptor> listTools() {
        return toolRegistry.listDescriptors();
    }

    @Override
    public ToolResult invoke(String toolName, String argumentsJson) {
        return toolRegistry.resolve(toolName)
                .map(resolved -> resolved.registration().provider().invoke(toolName, argumentsJson))
                .orElseGet(() -> new ToolResult(null, "未知工具：" + toolName, true, List.of()));
    }
}
