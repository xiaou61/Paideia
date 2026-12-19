package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.chat.ChatApi;
import io.github.xiaou61.plugento.kernel.api.chat.RunView;
import io.github.xiaou61.plugento.kernel.api.chat.SessionDetail;
import io.github.xiaou61.plugento.kernel.api.chat.SessionView;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sessions")
public class SessionController {

    public record CreateSessionRequest(String title, Long agentProfileId, Long externalRuntimeId) {}

    public record StartRunRequest(String content, java.util.List<Long> attachmentIds, String skillKey) {}

    private final ChatApi chatApi;

    public SessionController(ChatApi chatApi) {
        this.chatApi = chatApi;
    }

    @AuditAction(action = "session.create", description = "新建会话", targetType = "session")
    @PostMapping
    public SessionView create(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestBody(required = false) CreateSessionRequest request) {
        return chatApi.createSession(user.workspaceId(), user.userId(),
                request == null ? null : request.title(),
                request == null ? null : request.agentProfileId(),
                request == null ? null : request.externalRuntimeId());
    }

    @GetMapping
    public PageResult<SessionView> list(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return chatApi.listSessions(user.workspaceId(), user.userId(), PageQuery.of(page, size));
    }

    @GetMapping("/{sessionId}")
    public SessionDetail get(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long sessionId) {
        return chatApi.getSession(user.workspaceId(), user.userId(), sessionId);
    }

    @AuditAction(action = "session.delete", description = "删除会话", targetType = "session")
    @DeleteMapping("/{sessionId}")
    public ResponseEntity<Void> delete(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long sessionId) {
        chatApi.deleteSession(user.workspaceId(), user.userId(), sessionId);
        return ResponseEntity.noContent().build();
    }

    @AuditAction(action = "run.start", description = "发起 Agent 运行", targetType = "run")
    @PostMapping("/{sessionId}/runs")
    public RunView startRun(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long sessionId,
            @RequestBody StartRunRequest request,
            HttpServletRequest http) {
        RunView run = chatApi.startRun(user.workspaceId(), user.userId(), sessionId,
                request == null ? null : request.content(),
                request == null ? null : request.attachmentIds(),
                request == null ? null : request.skillKey());
        http.setAttribute(WebAuditSupport.TARGET_ID_ATTRIBUTE, String.valueOf(run.id()));
        return run;
    }
}
