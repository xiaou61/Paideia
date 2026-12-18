package io.github.xiaou61.plugento.builtin.harness;

import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import io.github.xiaou61.plugento.kernel.api.core.ToolCall;
import io.github.xiaou61.plugento.kernel.api.core.ToolResult;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEngine;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEvent;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEventSink;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessRequest;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessRun;
import io.github.xiaou61.plugento.kernel.api.model.ModelRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 默认 Harness：纯 Java 薄循环（最多 20 步）。
 * 模型请求工具时依次经内核 ToolGateway 执行并把结果回填给模型；模型不再请求工具时产出最终回答。
 */
public class DefaultHarnessEngine implements HarnessEngine {

    private static final int MAX_STEPS = 20;

    @Override
    public HarnessRun start(HarnessRequest request, HarnessEventSink sink) {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        Thread.ofVirtual().name("plugento-harness-" + request.runId()).start(() -> {
            if (cancelled.get()) {
                return;
            }
            try {
                runLoop(request, sink, cancelled);
            } catch (RuntimeException e) {
                if (!cancelled.get()) {
                    String message = e.getMessage();
                    sink.emit(new HarnessEvent.RunFailed(
                            message == null || message.isBlank() ? e.getClass().getSimpleName() : message));
                }
            }
        });
        return new HarnessRun() {
            @Override
            public void resume(boolean approved) {
                // 人工确认由内核 ToolGateway 的等待/恢复处理
            }

            @Override
            public void cancel() {
                cancelled.set(true);
            }
        };
    }

    private void runLoop(HarnessRequest request, HarnessEventSink sink, AtomicBoolean cancelled) {
        List<ChatMessage> baseMessages = new ArrayList<>();
        if (request.systemPrompt() != null && !request.systemPrompt().isBlank()) {
            baseMessages.add(new ChatMessage("system", request.systemPrompt()));
        }
        baseMessages.addAll(request.messages());

        List<ChatMessage> loopMessages = new ArrayList<>();
        for (int step = 0; step < MAX_STEPS; step++) {
            if (cancelled.get()) {
                return;
            }
            List<ChatMessage> allMessages = new ArrayList<>(baseMessages);
            allMessages.addAll(loopMessages);
            ModelRequest modelRequest = new ModelRequest(
                    request.modelProfileId(),
                    request.workspaceId(),
                    request.runId(),
                    allMessages,
                    request.tools());

            StringBuilder stepText = new StringBuilder();
            List<ToolCall> toolCalls = new ArrayList<>();
            request.modelGateway().stream(modelRequest, chunk -> {
                if (cancelled.get()) {
                    return;
                }
                if (chunk.textDelta() != null && !chunk.textDelta().isEmpty()) {
                    stepText.append(chunk.textDelta());
                    sink.emit(new HarnessEvent.TextDelta(chunk.textDelta()));
                }
                if (!chunk.toolCalls().isEmpty()) {
                    toolCalls.addAll(chunk.toolCalls());
                }
                if (chunk.done()) {
                    int prompt = chunk.promptTokens() == null ? 0 : chunk.promptTokens();
                    int completion = chunk.completionTokens() == null ? 0 : chunk.completionTokens();
                    sink.emit(new HarnessEvent.Usage(prompt, completion));
                }
            });
            if (cancelled.get()) {
                return;
            }
            if (toolCalls.isEmpty()) {
                String text = stepText.toString();
                sink.emit(new HarnessEvent.MessageDone(text));
                sink.emit(new HarnessEvent.RunCompleted(text));
                return;
            }
            loopMessages.add(new ChatMessage("assistant", stepText.toString(), toolCalls, null));
            for (ToolCall call : toolCalls) {
                if (cancelled.get()) {
                    return;
                }
                ToolResult result = request.toolGateway().invoke(request.runId(), request.workspaceId(), call);
                if (cancelled.get()) {
                    return;
                }
                String content = result == null ? "" : result.content();
                loopMessages.add(new ChatMessage("tool", content, List.of(), call.id()));
            }
        }
        sink.emit(new HarnessEvent.RunFailed("超过最大步数 " + MAX_STEPS));
    }
}
