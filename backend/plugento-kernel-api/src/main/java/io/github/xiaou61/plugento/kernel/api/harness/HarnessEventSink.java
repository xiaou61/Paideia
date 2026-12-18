package io.github.xiaou61.plugento.kernel.api.harness;

/** 内核提供给 HarnessEngine 的事件出口。 */
@FunctionalInterface
public interface HarnessEventSink {

    void emit(HarnessEvent event);
}
