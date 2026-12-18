package io.github.xiaou61.plugento.builtin.mcp;

import io.github.xiaou61.plugento.common.util.Errors;
import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.kernel.api.core.ArtifactRef;
import io.github.xiaou61.plugento.kernel.api.mcp.McpCallResult;
import io.github.xiaou61.plugento.kernel.api.mcp.McpHost;
import io.github.xiaou61.plugento.kernel.api.mcp.McpServerSpec;
import io.github.xiaou61.plugento.kernel.api.mcp.McpSession;
import io.github.xiaou61.plugento.kernel.api.mcp.McpToolDefinition;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.spec.McpClientTransport;
import io.modelcontextprotocol.spec.McpSchema;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.Deque;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 默认 McpHost：用官方 MCP Java SDK 的 StdioClientTransport 拉起插件子进程。
 * 每个进程仅保留 stderr 到日志；插件的 stdout 专用于 MCP 协议。
 */
public class StdioMcpHost implements McpHost {

    private static final Logger log = LoggerFactory.getLogger(StdioMcpHost.class);
    private static final int MAX_LOG_LINES = 200;

    private final Map<String, Deque<String>> logs = new ConcurrentHashMap<>();
    private final Map<String, Boolean> connected = new ConcurrentHashMap<>();

    @Override
    public List<String> logs(String extensionId, int limit) {
        Deque<String> deque = logs.get(extensionId);
        if (deque == null) {
            return List.of();
        }
        int max = Math.max(1, Math.min(limit, 500));
        List<String> all;
        synchronized (deque) {
            all = new ArrayList<>(deque);
        }
        int from = Math.max(0, all.size() - max);
        return List.copyOf(all.subList(from, all.size()));
    }

    @Override
    public boolean isConnected(String extensionId) {
        return Boolean.TRUE.equals(connected.get(extensionId));
    }

    private void appendLog(String extensionId, String line) {
        if (extensionId == null || line == null) {
            return;
        }
        Deque<String> deque = logs.computeIfAbsent(extensionId, ignored -> new ConcurrentLinkedDeque<>());
        synchronized (deque) {
            deque.addLast(java.time.Instant.now() + " " + line);
            while (deque.size() > MAX_LOG_LINES) {
                deque.pollFirst();
            }
        }
    }

    @Override
    public McpSession connect(McpServerSpec spec) {
        String command = spec.command();
        List<String> args = spec.args();
        McpJsonMapper mapper = McpJsonMapper.getDefault();
        McpClientTransport transport;
        if (command.startsWith("http://") || command.startsWith("https://")) {
            // 允许通过 McpHost 槽位直连远程 Streamable HTTP MCP 服务（如第三方 MCP 平台/网关）
            transport = HttpClientStreamableHttpTransport.builder(command)
                    .jsonMapper(mapper)
                    .build();
        } else {
            Path workDir = spec.cwd() == null || spec.cwd().isBlank()
                    ? null
                    : Path.of(spec.cwd()).toAbsolutePath().normalize();
            ServerParameters parameters = ServerParameters.builder(command)
                    .args(args)
                    .env(spec.env())
                    .build();
            StdioClientTransport stdio = new StdioClientTransport(parameters, mapper) {
                @Override
                protected ProcessBuilder getProcessBuilder() {
                    ProcessBuilder builder = super.getProcessBuilder();
                    if (workDir != null) {
                        builder.directory(workDir.toFile());
                    }
                    return builder;
                }
            };
            stdio.setStdErrorHandler(line -> {
                appendLog(spec.extensionId(), line);
                log.debug("[plugin:{}] {}", spec.extensionId(), line);
            });
            transport = stdio;
        }

        McpSyncClient client = McpClient.sync(transport)
                .requestTimeout(Duration.ofSeconds(spec.timeoutSeconds()))
                .initializationTimeout(Duration.ofSeconds(20))
                .clientInfo(new McpSchema.Implementation("plugento", "0.0.1"))
                .build();
        try {
            client.initialize();
        } catch (RuntimeException e) {
            try {
                client.close();
            } catch (RuntimeException ignored) {
                // 初始化失败后尽力关闭
            }
            appendLog(spec.extensionId(), "[启动失败] " + Errors.message(e, 300));
            connected.put(spec.extensionId(), false);
            throw new IllegalStateException("MCP 插件启动失败：" + spec.extensionId()
                    + "（" + Errors.message(e) + "）", e);
        }
        connected.put(spec.extensionId(), true);
        return new SdkSession(client, spec.extensionId());
    }

    private final class SdkSession implements McpSession {
        private final McpSyncClient client;
        private final String extensionId;
        private volatile boolean closed;

        private SdkSession(McpSyncClient client, String extensionId) {
            this.client = client;
            this.extensionId = extensionId;
        }

        @Override
        public List<McpToolDefinition> listTools() {
            List<McpSchema.Tool> tools = client.listTools().tools();
            List<McpToolDefinition> out = new ArrayList<>();
            if (tools == null) {
                return out;
            }
            for (McpSchema.Tool tool : tools) {
                McpSchema.ToolAnnotations annotations = tool.annotations();
                boolean readOnly = annotations != null && Boolean.TRUE.equals(annotations.readOnlyHint());
                boolean destructive = annotations != null && Boolean.TRUE.equals(annotations.destructiveHint());
                out.add(new McpToolDefinition(
                        tool.name(),
                        tool.description() == null ? "" : tool.description(),
                        schemaJson(tool),
                        readOnly,
                        destructive));
            }
            return out;
        }

        @Override
        public McpCallResult callTool(String toolName, String argumentsJson) {
            Map<String, Object> arguments = parseArguments(argumentsJson);
            McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest(toolName, arguments));
            StringBuilder text = new StringBuilder();
            if (result.content() != null) {
                for (McpSchema.Content content : result.content()) {
                    if (content instanceof McpSchema.TextContent textContent) {
                        if (text.length() > 0) {
                            text.append('\n');
                        }
                        text.append(textContent.text());
                    }
                }
            }
            List<ArtifactRef> artifacts = parseArtifacts(result.structuredContent());
            boolean error = Boolean.TRUE.equals(result.isError());
            return new McpCallResult(text.toString(), error, artifacts);
        }

        @Override
        public boolean isAlive() {
            return !closed && client.isInitialized();
        }

        @Override
        public void close() {
            closed = true;
            connected.put(extensionId, false);
            try {
                client.closeGracefully();
            } catch (RuntimeException e) {
                try {
                    client.close();
                } catch (RuntimeException ignored) {
                    // 进程可能已经退出
                }
            }
        }
    }

    private static String schemaJson(McpSchema.Tool tool) {
        McpSchema.JsonSchema schema = tool.inputSchema();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("type", schema != null && schema.type() != null ? schema.type() : "object");
        out.put("properties", schema != null && schema.properties() != null ? schema.properties() : Map.of());
        if (schema != null && schema.required() != null && !schema.required().isEmpty()) {
            out.put("required", schema.required());
        }
        if (schema != null && schema.additionalProperties() != null) {
            out.put("additionalProperties", schema.additionalProperties());
        }
        try {
            return Json.stringify(out);
        } catch (Exception e) {
            return "{\"type\":\"object\",\"properties\":{}}";
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parseArguments(String argumentsJson) {
        if (argumentsJson == null || argumentsJson.isBlank()) {
            return Map.of();
        }
        try {
            Object parsed = Json.mapper().readValue(argumentsJson, Object.class);
            if (parsed instanceof Map<?, ?> map) {
                Map<String, Object> out = new LinkedHashMap<>();
                map.forEach((key, value) -> out.put(String.valueOf(key), value));
                return out;
            }
            throw new IllegalArgumentException("工具参数必须是 JSON 对象");
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("工具参数不是合法 JSON", e);
        }
    }

    private static List<ArtifactRef> parseArtifacts(Object structured) {
        List<ArtifactRef> out = new ArrayList<>();
        if (!(structured instanceof Map<?, ?> map)) {
            return out;
        }
        Object artifacts = map.get("artifacts");
        if (!(artifacts instanceof List<?> list)) {
            return out;
        }
        for (Object item : list) {
            if (item instanceof Map<?, ?> artifact) {
                Object file = artifact.get("file");
                Object name = artifact.get("name");
                if (file != null && !String.valueOf(file).isBlank()) {
                    out.add(new ArtifactRef(String.valueOf(file),
                            name == null ? String.valueOf(file) : String.valueOf(name)));
                }
            }
        }
        return out;
    }
}
