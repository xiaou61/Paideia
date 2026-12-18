package io.github.xiaou61.plugento.pluginsdk;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Plugento Java 插件 SDK：统一处理 MCP stdio 的 initialize / tools/list / tools/call。
 *
 * <pre>{@code
 * Plugin plugin = new Plugin("hello-plugin", "0.1.0");
 * plugin.tool("hello", "向某人问好", Map.of("type", "object"), args -> "你好，" + args.get("name"), true, false);
 * plugin.serve();
 * }</pre>
 */
public final class Plugin {

    @FunctionalInterface
    public interface ToolHandler {
        Object handle(Map<String, Object> arguments) throws Exception;
    }

    public record ToolResult(String text, Map<String, Object> structuredContent, boolean isError) {}

    private record ToolSpec(String name, String description, Map<String, Object> inputSchema,
            boolean readOnly, boolean destructive, ToolHandler handler) {}

    private final String name;
    private final String version;
    private final Map<String, ToolSpec> tools = new LinkedHashMap<>();

    public Plugin(String name, String version) {
        this.name = name;
        this.version = version == null || version.isBlank() ? "0.1.0" : version;
    }

    public Plugin tool(String name, String description, Map<String, Object> inputSchema,
            ToolHandler handler, boolean readOnly, boolean destructive) {
        Map<String, Object> schema = inputSchema == null
                ? Map.of("type", "object", "properties", Map.of())
                : inputSchema;
        tools.put(name, new ToolSpec(name, description == null ? "" : description, schema,
                readOnly, destructive, handler));
        return this;
    }

    public Map<String, Object> handle(Map<String, Object> request) {
        Object methodValue = request.get("method");
        String method = methodValue == null ? "" : String.valueOf(methodValue);
        @SuppressWarnings("unchecked")
        Map<String, Object> params = request.get("params") instanceof Map<?, ?> map
                ? (Map<String, Object>) map
                : Map.of();
        Object id = request.get("id");
        return switch (method) {
            case "initialize" -> response(id, Map.of(
                    "protocolVersion", params.get("protocolVersion") == null
                            ? "2024-11-05" : params.get("protocolVersion"),
                    "capabilities", Map.of("tools", Map.of()),
                    "serverInfo", Map.of("name", name, "version", version)));
            case "notifications/initialized" -> null;
            case "ping" -> response(id, Map.of());
            case "tools/list" -> response(id, Map.of("tools", toolDefinitions()));
            case "tools/call" -> response(id, callTool(params));
            default -> id == null ? null : Map.of(
                    "jsonrpc", "2.0",
                    "id", id,
                    "error", Map.of("code", -32601, "message", "Method not found: " + method));
        };
    }

    private List<Map<String, Object>> toolDefinitions() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ToolSpec spec : tools.values()) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("name", spec.name());
            map.put("description", spec.description());
            map.put("inputSchema", spec.inputSchema());
            map.put("annotations", Map.of("readOnlyHint", spec.readOnly(), "destructiveHint", spec.destructive()));
            out.add(map);
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> callTool(Map<String, Object> params) {
        String toolName = params.get("name") == null ? "" : String.valueOf(params.get("name"));
        Map<String, Object> arguments = params.get("arguments") instanceof Map<?, ?> map
                ? (Map<String, Object>) map
                : Map.of();
        ToolSpec spec = tools.get(toolName);
        if (spec == null) {
            return Map.of("content", List.of(Map.of("type", "text", "text", "未知工具：" + toolName)), "isError", true);
        }
        try {
            Object result = spec.handler().handle(arguments);
            if (result instanceof ToolResult toolResult) {
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("content", List.of(Map.of("type", "text", "text", toolResult.text() == null ? "" : toolResult.text())));
                out.put("isError", toolResult.isError());
                if (toolResult.structuredContent() != null) {
                    out.put("structuredContent", toolResult.structuredContent());
                }
                return out;
            }
            return Map.of("content", List.of(Map.of("type", "text", "text", result == null ? "" : String.valueOf(result))),
                    "isError", false);
        } catch (Exception e) {
            return Map.of("content", List.of(Map.of("type", "text", "text", "工具执行失败：" + e.getMessage())),
                    "isError", true);
        }
    }

    private static Map<String, Object> response(Object id, Map<String, Object> result) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("jsonrpc", "2.0");
        map.put("id", id);
        map.put("result", result);
        return map;
    }

    public void serve() throws IOException {
        serve(System.in, System.out);
    }

    public void serve(java.io.InputStream input, java.io.OutputStream output) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        PrintStream writer = new PrintStream(output, true, StandardCharsets.UTF_8);
        String line;
        while ((line = reader.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            try {
                Map<String, Object> request = Json.parseObject(line);
                Map<String, Object> response = handle(request);
                if (response != null) {
                    writer.println(Json.stringify(response));
                }
            } catch (IllegalArgumentException e) {
                System.err.println("[" + name + "] invalid json: " + line.substring(0, Math.min(200, line.length())));
            }
        }
    }
}
