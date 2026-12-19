package io.github.xiaou61.plugento.kernel.api.execution;

import io.github.xiaou61.plugento.kernel.api.harness.HarnessEventSink;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessRun;

/**
 * Agent 执行端口：内核默认执行体（NATIVE）之外，由可选模块按 AgentProfile.runtimeKind 注册自己的执行实现。
 * 内核只按运行时底座 kind 查找端口并启动，不感知具体模块。
 */
public interface AgentExecutionPort {

    /** 该端口是否支持指定的运行时底座 kind（例如 claude-code / codex / pi）。 */
    boolean supports(String kind);

    boolean isAvailable(long workspaceId, String kind);

    HarnessRun start(AgentExecutionRequest request, HarnessEventSink sink);
}
