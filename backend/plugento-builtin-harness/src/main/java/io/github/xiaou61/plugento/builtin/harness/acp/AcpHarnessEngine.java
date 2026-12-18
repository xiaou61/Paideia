package io.github.xiaou61.plugento.builtin.harness.acp;

import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEngine;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEvent;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEventSink;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessRequest;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessRun;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 外部 Harness 适配：通过 Agent Client Protocol (ACP v1, JSON-RPC over stdio)
 * 启动外部 agent 进程（如 goose acp），把 session/update 中的 agent_message_chunk 归一化成 HarnessEvent。
 * 这是可选槽位实现（extension id = harness-acp），不替代默认薄循环。
 */
public class AcpHarnessEngine implements HarnessEngine {

    private static final Logger log = LoggerFactory.getLogger(AcpHarnessEngine.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final List<String> command;
    private final Path workingDirectory;

    public AcpHarnessEngine(List<String> command, Path workingDirectory) {
        if (command == null || command.isEmpty()) {
            throw new IllegalArgumentException("ACP harness 需要配置启动命令");
        }
        this.command = List.copyOf(command);
        this.workingDirectory = workingDirectory == null ? Path.of("").toAbsolutePath() : workingDirectory;
    }

    @Override
    public HarnessRun start(HarnessRequest request, HarnessEventSink sink) {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        Process process;
        try {
            process = new ProcessBuilder(command)
                    .directory(workingDirectory.toFile())
                    .redirectErrorStream(false)
                    .start();
        } catch (IOException e) {
            sink.emit(new HarnessEvent.RunFailed("无法启动 ACP agent：" + e.getMessage()));
            return new HarnessRun() {
                @Override
                public void resume(boolean approved) {}

                @Override
                public void cancel() {}
            };
        }
        Thread.ofVirtual().name("acp-stderr-" + request.runId()).start(() -> {
            try (BufferedReader err = new BufferedReader(
                    new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = err.readLine()) != null) {
                    log.debug("[acp:{}] {}", request.runId(), line);
                }
            } catch (IOException ignored) {
                // 进程结束
            }
        });

        Thread.ofVirtual().name("acp-run-" + request.runId()).start(() -> {
            AcpSession session = new AcpSession(process, sink, cancelled, workingDirectory);
            try {
                session.runTurn(request);
            } catch (RuntimeException e) {
                if (!cancelled.get()) {
                    String message = e.getMessage();
                    sink.emit(new HarnessEvent.RunFailed(
                            message == null || message.isBlank() ? "ACP harness 运行失败" : message));
                }
            } finally {
                session.close();
            }
        });

        return new HarnessRun() {
            @Override
            public void resume(boolean approved) {}

            @Override
            public void cancel() {
                cancelled.set(true);
                try {
                    process.destroy();
                } catch (RuntimeException ignored) {
                    // 进程可能已经退出
                }
            }
        };
    }

    private static final class AcpSession {
        private final Process process;
        private final HarnessEventSink sink;
        private final AtomicBoolean cancelled;
        private final Path workingDirectory;
        private final BufferedWriter writer;
        private final BufferedReader reader;
        private int nextId = 1;
        private String sessionId;
        private final StringBuilder fullText = new StringBuilder();

        private AcpSession(Process process, HarnessEventSink sink, AtomicBoolean cancelled, Path workingDirectory) {
            this.process = process;
            this.sink = sink;
            this.cancelled = cancelled;
            this.workingDirectory = workingDirectory;
            this.writer = new BufferedWriter(
                    new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
            this.reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        }

        void runTurn(HarnessRequest request) {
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
            newSessionParams.put("cwd", workingDirectory.toString());
            newSessionParams.put("mcpServers", List.of());
            JsonNode sessionResult = request("session/new", newSessionParams);
            sessionId = sessionResult.path("sessionId").asText("");
            if (sessionId.isBlank()) {
                throw new IllegalStateException("ACP agent 未返回 sessionId");
            }
            if (cancelled.get()) {
                return;
            }

            Map<String, Object> promptParams = new LinkedHashMap<>();
            promptParams.put("sessionId", sessionId);
            promptParams.put("prompt", List.of(Map.of("type", "text", "text", promptText(request))));
            request("session/prompt", promptParams);
            if (cancelled.get()) {
                return;
            }
            String text = fullText.toString();
            sink.emit(new HarnessEvent.MessageDone(text));
            sink.emit(new HarnessEvent.RunCompleted(text));
        }

        private String promptText(HarnessRequest request) {
            StringBuilder builder = new StringBuilder();
            if (request.systemPrompt() != null && !request.systemPrompt().isBlank()) {
                builder.append("系统提示：").append(request.systemPrompt()).append("\n\n");
            }
            for (ChatMessage message : request.messages()) {
                builder.append(message.role()).append(": ").append(message.content()).append('\n');
            }
            return builder.toString().strip();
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
                if (cancelled.get()) {
                    throw new IllegalStateException("已取消");
                }
                JsonNode message = readMessage();
                if (message == null) {
                    throw new IllegalStateException("ACP agent 已退出");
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
            if ("agent_message_chunk".equals(kind)) {
                JsonNode content = update.path("content");
                if ("text".equals(content.path("type").asText())) {
                    String text = content.path("text").asText("");
                    if (!text.isEmpty()) {
                        fullText.append(text);
                        sink.emit(new HarnessEvent.TextDelta(text));
                    }
                }
            }
        }

        private void handleAgentRequest(JsonNode message) {
            String method = message.path("method").asText();
            JsonNode idNode = message.get("id");
            if ("session/request_permission".equals(method)) {
                Map<String, Object> result = Map.of("outcome", Map.of("outcome", "cancelled"));
                send(Map.of("jsonrpc", "2.0", "id", idNode, "result", result));
            } else {
                send(Map.of("jsonrpc", "2.0", "id", idNode,
                        "error", Map.of("code", -32601, "message", "Method not supported by Plugento ACP client")));
            }
        }

        private void send(Map<String, Object> payload) {
            try {
                writer.write(JSON.writeValueAsString(payload));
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
                        return JSON.readTree(line);
                    }
                }
                return null;
            } catch (IOException e) {
                throw new IllegalStateException("读取 ACP agent 失败", e);
            }
        }

        void close() {
            if (sessionId != null && !cancelled.get() && process.isAlive()) {
                try {
                    Map<String, Object> cancel = new LinkedHashMap<>();
                    cancel.put("jsonrpc", "2.0");
                    cancel.put("method", "session/cancel");
                    cancel.put("params", Map.of("sessionId", sessionId));
                    send(cancel);
                } catch (RuntimeException ignored) {
                    // 尽力通知
                }
            }
            try {
                process.destroy();
            } catch (RuntimeException ignored) {
                // 已退出
            }
        }
    }
}
