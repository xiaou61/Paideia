package io.github.xiaou61.plugento.kernel.api.chat;

import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.util.List;
import java.util.function.Consumer;

/** 内核提供给 Web 层的会话与运行端口。 */
public interface ChatApi {

    default SessionView createSession(long workspaceId, long userId, String title, Long agentProfileId) {
        return createSession(workspaceId, userId, title, agentProfileId, null);
    }

    /** 新建会话：agentProfileId 绑定自建 Agent，externalRuntimeId 绑定外部 Agent（二者互斥）。 */
    SessionView createSession(long workspaceId, long userId, String title, Long agentProfileId,
            Long externalRuntimeId);

    PageResult<SessionView> listSessions(long workspaceId, long userId, PageQuery query);

    SessionDetail getSession(long workspaceId, long userId, long sessionId);

    void deleteSession(long workspaceId, long userId, long sessionId);

    /** 可用技能（来自已装插件贡献的技能文件）。 */
    List<SkillView> listSkills(long workspaceId);

    RunView startRun(long workspaceId, long userId, long sessionId, String content,
            List<Long> attachmentIds, String skillKey);

    RunView getRun(long workspaceId, long userId, long runId);

    void cancelRun(long workspaceId, long userId, long runId);

    /** 答复一次等待中的工具确认；接口幂等：已处理或不存在时静默返回。 */
    void confirmRun(long workspaceId, long userId, long runId, long stepId, boolean approve);

    /**
     * 订阅一次 Run 的事件流：先回放 {@code afterSeq} 之后的历史事件，再接实时事件。
     * 收到 {@code run.finished} 后订阅自动结束；调用方也可以主动 close。
     */
    RunSubscription subscribeRun(long workspaceId, long userId, long runId, long afterSeq,
            Consumer<RunStreamEvent> listener);
}
