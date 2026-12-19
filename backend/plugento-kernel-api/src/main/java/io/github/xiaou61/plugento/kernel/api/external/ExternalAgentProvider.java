package io.github.xiaou61.plugento.kernel.api.external;

import io.github.xiaou61.plugento.kernel.api.harness.HarnessEventSink;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessRun;
import java.util.List;

/**
 * 外部 Agent 运行时端口（可选模块 plugento-external-agent 在开启时提供实现）。
 * 外部 Agent 自带执行循环，不使用 14 个槽位；内核只负责会话、Run 状态、SSE 与追踪。
 */
public interface ExternalAgentProvider {

    boolean available();

    List<ExternalAgentInfo> listEnabled(long workspaceId);

    boolean isAvailable(long workspaceId, long runtimeId);

    /** 启动一次外部 Agent 运行；实现需自行处理沙箱、进程与协议，并通过 sink 输出归一化事件。 */
    HarnessRun start(ExternalRunRequest request, HarnessEventSink sink);
}
