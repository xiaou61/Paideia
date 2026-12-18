package io.github.xiaou61.plugento.kernel.api.tool;

import io.github.xiaou61.plugento.kernel.api.core.ToolCall;
import io.github.xiaou61.plugento.kernel.api.core.ToolResult;

/** 内核提供给 Harness 的工具回调：策略判定、人工确认、run_steps 落库、产物登记都在这里。 */
public interface ToolGateway {

    ToolResult invoke(String runId, String workspaceId, ToolCall call);
}
