package io.github.xiaou61.plugento.kernel.api.harness;

/** HarnessEngine 输出给内核的归一化事件；SSE 与前端只认这一套模型。 */
public sealed interface HarnessEvent {

    record TextDelta(String text) implements HarnessEvent {}

    record MessageDone(String text) implements HarnessEvent {}

    record Usage(int promptTokens, int completionTokens) implements HarnessEvent {}

    record ToolRequested(String toolCallId, String toolName, String argumentsJson) implements HarnessEvent {}

    record ToolFinished(String toolCallId, boolean error) implements HarnessEvent {}

    record RunCompleted(String finalText) implements HarnessEvent {}

    record RunFailed(String errorMessage) implements HarnessEvent {}
}
