package io.github.xiaou61.plugento.kernel.api.execution;

import io.github.xiaou61.plugento.kernel.api.harness.HarnessEventSink;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessRun;

/**
 * Agent 执行端口：内核默认执行体（NATIVE）之外，由可选模块按 kind 注册自己的执行实现。
 * 内核只按会话绑定的 kind 查找端口并启动，不感知具体模块。
 */
public interface AgentExecutionPort {

    /** 绑定的执行体类型，例如 EXTERNAL；同一 kind 只应有一个启用的实现。 */
    String kind();

    boolean isAvailable(long workspaceId, long refId);

    HarnessRun start(AgentExecutionRequest request, HarnessEventSink sink);
}
