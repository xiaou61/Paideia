package io.github.xiaou61.plugento.external.acp;

import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.common.util.Texts;
import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEvent;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEventSink;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import tools.jackson.databind.JsonNode;

/**
 * 外部 Agent 的 ACP v1（JSON-RPC 2.0 over stdio）客户端：
 * initialize → session/new → session/prompt，把 session/update 归一化为 HarnessEvent，
 * 并按权限档自动答复 session/request_permission（权限边界由外层沙箱兜底）。
 */
public final class AcpExternalClient {

    private static final Set<String> READ_KINDS = Set.of("read", "search");
    private static final Set<String> WORKSPACE_WRITE_KINDS = Set.of("read", "search", "edit", "delete", "move", "switch_mode");
    private static final int MAX_HISTORY_MESSAGES = 20;
    private static final int MAX_MESSAGE_CHARS = 6000;

    private final BufferedReader reader;
    private final BufferedWriter writer;
    private final HarnessEventSink sink;
    private final AtomicBoolean cancelled;
    private final AtomicBoolean timedOut;
    private final String agentCwd;
    private final String permissionMode;
    private final String prompt;
    private final StringBuilder fullText = new StringBuilder();
    private final Map<String, Boolean> seenToolCalls = new ConcurrentHashMap<>();
    private int nextId = 1;
    private String sessionId;
    private boolean promptStarted;

    public AcpExternalClient(java.io.InputStream input, java.io.OutputStream output, String agentCwd,
            String permissionMode, String prompt, HarnessEventSink sink, AtomicBoolean cancelled, AtomicBoolean timedOut) {
        this.reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        this.writer = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8));
        this.agentCwd = agentCwd;
        this.permissionMode = permissionMode == null ? "WORKSPACE_WRITE" : permissionMode.toUpperCase(Locale.ROOT);
        this.prompt = prompt;
        this.sink = sink;
        this.cancelled = cancelled;
        this.timedOut = timedOut;
    }

    public static String buildPrompt(List<ChatMessage> history, List<String> attachmentNames) {
        List<ChatMessage> messages = history == null ? List.of() : history;
        int from = Math.max(0, messages.size() - MAX_HISTORY_MESSAGES);
        List<ChatMessage> recent = messages.subList(from, messages.size());
        StringBuilder builder = new StringBuilder();
        if (recent.size() == 1 && "user".equalsIgnoreCase(recent.get(0).role())) {
            builder.append(Texts.truncate(recent.get(0).content(), MAX_MESSAGE_CHARS));
        } else {
            for (ChatMessage message : recent) {
                String role = message.role() == null ? "" : message.role().toLowerCase(Locale.ROOT);
                if ("system".equals(role) || "tool".equals(role)) {
                    continue;
                }
                if (builder.length() > 0) {
                    builder.append("\n\n");
                }
                builder.append("assistant".equals(role) ? "助手：" : "用户：");
                builder.append(Texts.truncate(message.content(), MAX_MESSAGE_CHARS));
            }
        }
        if (attachmentNames != null && !attachmentNames.isEmpty()) {
            builder.append("\n\n（附件文件已放入当前工作目录：").append(String.join("、", attachmentNames)).append("）");
        }
        return builder.toString().strip();
    }

    public void runTurn() {
        try {
            Map<String, Object> initParams = new LinkedHashMap<>();
            initParams.put("protocolVersion", 1);
            initParams.put("clientCapabilities", Map.of());
            initParams.put("clientInfo", Map.of("name", "plugento", "version", "0.0.1"));
            JsonNode initResult = request("initialize", initParams);
            int protocolVersion = initResult.path("protocolVersion").asInt(0);
            if (protocolVersion != 1) {
                throw new IllegalStateException("不支持的 ACP 协议版本：" + protocolVersion);
            }

            Map<String, Object> newSessionParams = new LinkedHashMap<>();
            newSessionParams.put("cwd", agentCwd);
            newSessionParams.put("mcpServers", List.of());
            JsonNode sessionResult = request("session/new", newSessionParams);
            sessionId = sessionResult.path("sessionId").asText("");
            if (sessionId.isBlank()) {
                throw new IllegalStateException("ACP agent 未返回 sessionId");
            }
            if (cancelled.get() || timedOut.get()) {
                return;
            }

            Map<String, Object> promptParams = new LinkedHashMap<>();
            promptParams.put("sessionId", sessionId);
            promptParams.put("prompt", List.of(Map.of("type", "text", "text", prompt)));
            promptStarted = true;
            request("session/prompt", promptParams);
            if (cancelled.get() || timedOut.get()) {
                return;
            }
            String text = fullText.toString();
            sink.emit(new HarnessEvent.MessageDone(text));
            sink.emit(new HarnessEvent.RunCompleted(text));
        } finally {
            cancelSession();
        }
    }

    private JsonNode request(String method, Map<String, Object> params) {
        int id = nextId++;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("jsonrpc", "2.0");
        payload.put("id", id);
        payload.put("method", method);
        payload.put("params", params);
        send(payload);
        while (true) {
            JsonNode message = readMessage();
            if (message == null) {
                if (timedOut.get()) {
                    throw new IllegalStateException("外部 Agent 运行超时");
                }
                if (cancelled.get()) {
                    throw new IllegalStateException("已取消");
                }
                throw new IllegalStateException("外部 Agent 已退出");
            }
            if (message.has("method")) {
                if (message.has("id")) {
                    handleAgentRequest(message);
                } else {
                    handleNotification(message);
                }
                continue;
            }
            if (message.has("id") && message.get("id").asInt(-1) == id) {
                JsonNode error = message.get("error");
                if (error != null && !error.isNull()) {
                    throw new IllegalStateException("ACP error: " + error.path("message").asText());
                }
                return message.get("result");
            }
        }
    }

    private void handleNotification(JsonNode message) {
        if (!"session/update".equals(message.path("method").asText())) {
            return;
        }
        JsonNode update = message.path("params").path("update");
        String kind = update.path("sessionUpdate").asText();
        switch (kind) {
            case "agent_message_chunk" -> {
                if (!promptStarted) {
                    return;
                }
                JsonNode content = update.path("content");
                if ("text".equals(content.path("type").asText())) {
                    String text = content.path("text").asText("");
                    if (!text.isEmpty()) {
                        fullText.append(text);
                        sink.emit(new HarnessEvent.TextDelta(text));
                    }
                }
            }
            case "tool_call" -> handleToolUpdate(update, true);
            case "tool_call_update" -> handleToolUpdate(update, false);
            default -> {
                // 其他 update（thought、plan、usage 等）暂不映射到工作台事件
            }
        }
    }

    private void handleToolUpdate(JsonNode update, boolean first) {
        String toolCallId = update.path("toolCallId").asText("");
        if (toolCallId.isBlank()) {
            return;
        }
        boolean completedOrFailed = "completed".equals(update.path("status").asText())
                || "failed".equals(update.path("status").asText());
        if ((first || seenToolCalls.putIfAbsent(toolCallId, Boolean.TRUE) == null) && !completedOrFailed) {
            String title = update.path("title").asText("");
            if (title.isBlank()) {
                title = update.path("kind").asText("外部工具");
            }
            JsonNode rawInput = update.get("rawInput");
            String args = rawInput == null || rawInput.isNull()
                    ? "{}" : Json.stringifyOrFallback(rawInput, "{}");
            sink.emit(new HarnessEvent.ToolRequested(toolCallId, title, args));
        }
        if (completedOrFailed && seenToolCalls.remove(toolCallId) != null) {
            sink.emit(new HarnessEvent.ToolFinished(toolCallId, "failed".equals(update.path("status").asText())));
        }
    }

    private void handleAgentRequest(JsonNode message) {
        String method = message.path("method").asText();
        JsonNode idNode = message.get("id");
        if ("session/request_permission".equals(method)) {
            JsonNode params = message.path("params");
            JsonNode toolCall = params.path("toolCall");
            String optionId = choosePermissionOption(toolCall, params.path("options"));
            Object outcome = optionId == null
                    ? Map.of("outcome", "cancelled")
                    : Map.of("outcome", "selected", "optionId", optionId);
            send(Map.of("jsonrpc", "2.0", "id", idNode, "result", Map.of("outcome", outcome)));
            return;
        }
        send(Map.of("jsonrpc", "2.0", "id", idNode,
                "error", Map.of("code", -32601, "message", "Method not supported by Plugento ACP client")));
    }

    private String choosePermissionOption(JsonNode toolCall, JsonNode options) {
        String kind = toolCall == null || toolCall.isNull() ? "" : toolCall.path("kind").asText("");
        kind = kind.toLowerCase(Locale.ROOT);
        boolean allowed = switch (permissionMode) {
            case "FULL_AUTO" -> true;
            case "WORKSPACE_WRITE" -> kind.isEmpty() || WORKSPACE_WRITE_KINDS.contains(kind);
            default -> READ_KINDS.contains(kind);
        };
        if (!allowed || options == null || !options.isArray()) {
            return null;
        }
        String fallback = null;
        for (JsonNode option : options) {
            String optionKind = option.path("kind").asText("");
            String optionId = option.path("optionId").asText("");
            if (optionId.isBlank()) {
                continue;
            }
            if ("allow_once".equals(optionKind)) {
                return optionId;
            }
            if (optionKind.startsWith("allow") && fallback == null) {
                fallback = optionId;
            }
        }
        return fallback;
    }

    private synchronized void send(Map<String, Object> payload) {
        try {
            writer.write(Json.stringify(payload));
            writer.write('\n');
            writer.flush();
        } catch (IOException e) {
            throw new IllegalStateException("写入 ACP agent 失败", e);
        }
    }

    private JsonNode readMessage() {
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    return Json.mapper().readTree(line);
                }
            }
            return null;
        } catch (IOException e) {
            if (cancelled.get() || timedOut.get()) {
                return null;
            }
            throw new IllegalStateException("读取 ACP agent 失败：" + e.getMessage(), e);
        }
    }

    private void cancelSession() {
        if (sessionId != null && !cancelled.get() && !timedOut.get()) {
            try {
                send(Map.of("jsonrpc", "2.0", "method", "session/cancel", "params", Map.of("sessionId", sessionId)));
            } catch (RuntimeException ignored) {
                // 尽力通知
            }
        }
    }
}
