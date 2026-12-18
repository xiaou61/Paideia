package io.github.xiaou61.plugento.kernel.api.harness;

/** Harness 槽位契约：内置薄循环、AgentScope 适配、ACP 外部 agent 都实现它。 */
public interface HarnessEngine {

    HarnessRun start(HarnessRequest request, HarnessEventSink sink);
}
