package io.github.xiaou61.plugento.builtin.mcp;

import io.github.xiaou61.plugento.kernel.api.core.ToolDescriptor;
import io.github.xiaou61.plugento.kernel.api.core.ToolResult;
import io.github.xiaou61.plugento.kernel.api.mcp.McpCallResult;
import io.github.xiaou61.plugento.kernel.api.mcp.McpHost;
import io.github.xiaou61.plugento.kernel.api.mcp.McpServerSpec;
import io.github.xiaou61.plugento.kernel.api.mcp.McpSession;
import io.github.xiaou61.plugento.kernel.api.tool.ToolProvider;
import java.util.ArrayList;
import java.util.List;

/**
 * 把一个 MCP 插件包装成内核的 ToolProvider：工具名统一加 {@code {extensionId}__} 前缀；
 * 会话懒启动，工具列表首次拉取后缓存，出错后重置以便下次重连。
 */
public class McpToolProvider implements ToolProvider {

    private final McpHost host;
    private final McpServerSpec spec;
    private final String extensionId;
    private volatile McpSession session;
    private volatile List<ToolDescriptor> cachedTools;

    public McpToolProvider(McpHost host, McpServerSpec spec, String extensionId) {
        this.host = host;
        this.spec = spec;
        this.extensionId = extensionId;
    }

    @Override
    public List<ToolDescriptor> listTools() {
        List<ToolDescriptor> current = cachedTools;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (cachedTools != null) {
                return cachedTools;
            }
            McpSession active = ensureSession();
            List<ToolDescriptor> mapped = new ArrayList<>();
            for (var tool : active.listTools()) {
                mapped.add(new ToolDescriptor(
                        extensionId + "__" + tool.name(),
                        tool.description(),
                        tool.inputSchemaJson(),
                        tool.readOnly(),
                        tool.destructive(),
                        extensionId));
            }
            cachedTools = List.copyOf(mapped);
            return cachedTools;
        }
    }

    @Override
    public ToolResult invoke(String toolName, String argumentsJson) {
        String prefix = extensionId + "__";
        if (!toolName.startsWith(prefix)) {
            throw new IllegalArgumentException("工具不属于当前插件：" + toolName);
        }
        String localName = toolName.substring(prefix.length());
        McpSession active = ensureSession();
        try {
            McpCallResult result = active.callTool(localName, argumentsJson);
            return new ToolResult(null, result.content(), result.error(), result.artifacts());
        } catch (RuntimeException e) {
            resetSession();
            throw e;
        }
    }

    private synchronized McpSession ensureSession() {
        if (session != null && session.isAlive()) {
            return session;
        }
        closeQuietly();
        session = host.connect(spec);
        cachedTools = null;
        return session;
    }

    private synchronized void resetSession() {
        closeQuietly();
        cachedTools = null;
    }

    private void closeQuietly() {
        McpSession old = session;
        session = null;
        if (old != null) {
            try {
                old.close();
            } catch (RuntimeException ignored) {
                // 进程可能已退出
            }
        }
    }
}
