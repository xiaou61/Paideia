package io.github.xiaou61.plugento.kernel.api.chat;

import java.util.List;
import java.util.function.Consumer;

/** 内核提供给 Web 层的会话与运行端口。 */
public interface ChatApi {

    SessionView createSession(long workspaceId, long userId, String title);

    List<SessionView> listSessions(long workspaceId, long userId);

    SessionDetail getSession(long workspaceId, long userId, long sessionId);

    void deleteSession(long workspaceId, long userId, long sessionId);

    RunView startRun(long workspaceId, long userId, long sessionId, String content);

    RunView getRun(long workspaceId, long userId, long runId);

    void cancelRun(long workspaceId, long userId, long runId);

    /**
     * 订阅一次 Run 的事件流：先回放 {@code afterSeq} 之后的历史事件，再接实时事件。
     * 收到 {@code run.finished} 后订阅自动结束；调用方也可以主动 close。
     */
    RunSubscription subscribeRun(long workspaceId, long userId, long runId, long afterSeq,
            Consumer<RunStreamEvent> listener);
}
