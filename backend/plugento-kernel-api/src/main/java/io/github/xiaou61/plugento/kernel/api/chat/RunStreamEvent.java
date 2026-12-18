package io.github.xiaou61.plugento.kernel.api.chat;

import java.util.Map;

/** SSE 事件的归一化载体：{@code seq} 单调递增，用于 afterSeq 重放。 */
public record RunStreamEvent(long seq, String type, Map<String, Object> data) {}
