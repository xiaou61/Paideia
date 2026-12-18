package io.github.xiaou61.plugento.builtin.llm;

import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import io.github.xiaou61.plugento.kernel.api.core.ToolCall;
import io.github.xiaou61.plugento.kernel.api.core.ToolDescriptor;
import io.github.xiaou61.plugento.kernel.api.model.ModelChunk;
import io.github.xiaou61.plugento.kernel.api.model.ModelEndpoint;
import io.github.xiaou61.plugento.kernel.api.model.ModelProvider;
import io.github.xiaou61.plugento.kernel.api.model.ModelRequest;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * OpenAI 兼容协议的 ModelProvider：POST {baseUrl}/chat/completions，解析 SSE 流。
 * 一个适配器覆盖 DeepSeek / 通义 / OpenAI / Ollama 等 OpenAI 兼容端点。
 */
public class OpenAiCompatibleModelProvider implements ModelProvider {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String EMPTY_SCHEMA = "{\"type\":\"object\",\"properties\":{}}";

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Override
    public void stream(ModelRequest request, ModelEndpoint endpoint, Consumer<ModelChunk> onChunk) {
        if (endpoint == null || endpoint.baseUrl() == null || endpoint.baseUrl().isBlank()) {
            throw new ModelCallException("模型服务地址未配置");
        }
        if (endpoint.model() == null || endpoint.model().isBlank()) {
            throw new ModelCallException("模型名称未配置");
        }
        String requestBody = buildRequestBody(request, endpoint);
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(chatCompletionsUrl(endpoint.baseUrl())))
                .timeout(Duration.ofSeconds(120))
                .header("Content-Type", "application/json")
                .header("Accept", "text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody));
        if (endpoint.apiKey() != null && !endpoint.apiKey().isBlank()) {
            builder.header("Authorization", "Bearer " + endpoint.apiKey());
        }

        HttpResponse<Stream<String>> response;
        try {
            response = client.send(builder.build(), HttpResponse.BodyHandlers.ofLines());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ModelCallException("模型调用被中断");
        } catch (IOException | RuntimeException e) {
            throw new ModelCallException("无法连接模型服务：" + safeMessage(e));
        }

        try (Stream<String> lines = response.body()) {
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String body = lines.limit(50).collect(Collectors.joining("\n"));
                String detail = body.isBlank() ? "" : "：" + truncate(body, 500);
                throw new ModelCallException("模型服务返回 HTTP " + response.statusCode() + detail);
            }
            parseSse(lines, onChunk);
        } catch (ModelCallException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ModelCallException("模型响应解析失败：" + safeMessage(e));
        }
    }

    private void parseSse(Stream<String> lines, Consumer<ModelChunk> onChunk) {
        Map<Integer, ToolCallAccumulator> toolCalls = new TreeMap<>();
        Integer promptTokens = null;
        Integer completionTokens = null;
        for (String line : (Iterable<String>) lines::iterator) {
            if (line == null) {
                continue;
            }
            String trimmed = line.trim();
            if (!trimmed.startsWith("data:")) {
                continue;
            }
            String payload = trimmed.substring(5).trim();
            if (payload.isEmpty()) {
                continue;
            }
            if ("[DONE]".equals(payload)) {
                break;
            }
            JsonNode chunk;
            try {
                chunk = JSON.readTree(payload);
            } catch (Exception malformed) {
                continue;
            }
            JsonNode usage = chunk.get("usage");
            if (usage != null && !usage.isNull()) {
                JsonNode pt = usage.get("prompt_tokens");
                JsonNode ct = usage.get("completion_tokens");
                if (pt != null && !pt.isNull()) {
                    promptTokens = pt.asInt();
                }
                if (ct != null && !ct.isNull()) {
                    completionTokens = ct.asInt();
                }
            }
            JsonNode choices = chunk.path("choices");
            if (choices.isArray() && choices.size() > 0) {
                JsonNode delta = choices.get(0).path("delta");
                JsonNode content = delta.get("content");
                if (content != null && !content.isNull()) {
                    String text = content.asText();
                    if (text != null && !text.isEmpty()) {
                        onChunk.accept(new ModelChunk(text, List.of(), false, null, null));
                    }
                }
                JsonNode toolCallsNode = delta.get("tool_calls");
                if (toolCallsNode != null && toolCallsNode.isArray()) {
                    for (JsonNode tc : toolCallsNode) {
                        int index = tc.path("index").asInt(0);
                        ToolCallAccumulator acc = toolCalls.computeIfAbsent(index, k -> new ToolCallAccumulator());
                        JsonNode id = tc.get("id");
                        if (id != null && !id.isNull() && !id.asText().isEmpty()) {
                            acc.id = id.asText();
                        }
                        JsonNode function = tc.path("function");
                        JsonNode name = function.get("name");
                        if (name != null && !name.isNull() && !name.asText().isEmpty()) {
                            acc.name = name.asText();
                        }
                        JsonNode arguments = function.get("arguments");
                        if (arguments != null && !arguments.isNull()) {
                            acc.arguments.append(arguments.asText());
                        }
                    }
                }
            }
        }
        List<ToolCall> calls = new ArrayList<>();
        for (ToolCallAccumulator acc : toolCalls.values()) {
            if (acc.name != null) {
                calls.add(new ToolCall(acc.id, acc.name, acc.arguments.toString()));
            }
        }
        onChunk.accept(new ModelChunk("", calls, true, promptTokens, completionTokens));
    }

    private String buildRequestBody(ModelRequest request, ModelEndpoint endpoint) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", endpoint.model());
        body.put("stream", true);

        List<Map<String, Object>> messages = new ArrayList<>();
        for (ChatMessage message : request.messages()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("role", message.role());
            item.put("content", message.content() == null ? "" : message.content());
            if ("tool".equals(message.role()) && message.toolCallId() != null) {
                item.put("tool_call_id", message.toolCallId());
            }
            if (!message.toolCalls().isEmpty()) {
                List<Map<String, Object>> toolCalls = new ArrayList<>();
                for (ToolCall call : message.toolCalls()) {
                    Map<String, Object> function = new LinkedHashMap<>();
                    function.put("name", call.name());
                    function.put("arguments", call.argumentsJson() == null ? "" : call.argumentsJson());
                    Map<String, Object> tc = new LinkedHashMap<>();
                    tc.put("id", call.id());
                    tc.put("type", "function");
                    tc.put("function", function);
                    toolCalls.add(tc);
                }
                item.put("tool_calls", toolCalls);
            }
            messages.add(item);
        }
        body.put("messages", messages);

        if (!request.tools().isEmpty()) {
            List<Map<String, Object>> tools = new ArrayList<>();
            for (ToolDescriptor tool : request.tools()) {
                Map<String, Object> function = new LinkedHashMap<>();
                function.put("name", tool.name());
                function.put("description", tool.description() == null ? "" : tool.description());
                function.put("parameters", parseSchema(tool.inputSchemaJson()));
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("type", "function");
                item.put("function", function);
                tools.add(item);
            }
            body.put("tools", tools);
        }
        try {
            return JSON.writeValueAsString(body);
        } catch (Exception e) {
            throw new ModelCallException("构造模型请求失败");
        }
    }

    private static JsonNode parseSchema(String schemaJson) {
        try {
            if (schemaJson != null && !schemaJson.isBlank()) {
                return JSON.readTree(schemaJson);
            }
            return JSON.readTree(EMPTY_SCHEMA);
        } catch (Exception e) {
            try {
                return JSON.readTree(EMPTY_SCHEMA);
            } catch (Exception impossible) {
                throw new IllegalStateException(impossible);
            }
        }
    }

    private static String chatCompletionsUrl(String baseUrl) {
        String base = baseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base.endsWith("/chat/completions") ? base : base + "/chat/completions";
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : truncate(message, 300);
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static final class ToolCallAccumulator {
        String id;
        String name;
        final StringBuilder arguments = new StringBuilder();
    }

    /** 模型调用失败（网络 / 上游 HTTP / 响应解析）；消息面向用户，不包含凭据。 */
    public static class ModelCallException extends RuntimeException {
        public ModelCallException(String message) {
            super(message);
        }
    }
}
