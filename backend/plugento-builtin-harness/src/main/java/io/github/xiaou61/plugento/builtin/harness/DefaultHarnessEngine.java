package io.github.xiaou61.plugento.builtin.harness;

import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEngine;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEvent;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEventSink;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessRequest;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessRun;
import io.github.xiaou61.plugento.kernel.api.model.ModelChunk;
import io.github.xiaou61.plugento.kernel.api.model.ModelRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 默认 Harness：纯 Java 薄循环（Step 1 只做文本对话，工具循环在 Step 2 接入 ToolGateway）。
 * 把一次 Run 放到虚拟线程上执行，立即返回可取消的句柄。
 */
public class DefaultHarnessEngine implements HarnessEngine {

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
                // Step 1 无人工确认步骤；Step 2 接入确认后在这里恢复
            }

            @Override
            public void cancel() {
                cancelled.set(true);
            }
        };
    }

    private void runLoop(HarnessRequest request, HarnessEventSink sink, AtomicBoolean cancelled) {
        List<ChatMessage> messages = new ArrayList<>();
        if (request.systemPrompt() != null && !request.systemPrompt().isBlank()) {
            messages.add(new ChatMessage("system", request.systemPrompt()));
        }
        messages.addAll(request.messages());

        ModelRequest modelRequest = new ModelRequest(
                request.modelProfileId(),
                request.workspaceId(),
                request.runId(),
                messages,
                request.tools());

        StringBuilder fullText = new StringBuilder();
        request.modelGateway().stream(modelRequest, chunk -> {
            if (cancelled.get()) {
                return;
            }
            if (chunk.textDelta() != null && !chunk.textDelta().isEmpty()) {
                fullText.append(chunk.textDelta());
                sink.emit(new HarnessEvent.TextDelta(chunk.textDelta()));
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
        String text = fullText.toString();
        sink.emit(new HarnessEvent.MessageDone(text));
        sink.emit(new HarnessEvent.RunCompleted(text));
    }
}
