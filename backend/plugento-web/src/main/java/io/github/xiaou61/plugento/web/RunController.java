package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.kernel.api.chat.ChatApi;
import io.github.xiaou61.plugento.kernel.api.chat.RunStreamEvent;
import io.github.xiaou61.plugento.kernel.api.chat.RunSubscription;
import io.github.xiaou61.plugento.kernel.api.chat.RunView;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/runs")
public class RunController {

    public record ConfirmRequest(long stepId, boolean approve) {}

    private final ChatApi chatApi;

    public RunController(ChatApi chatApi) {
        this.chatApi = chatApi;
    }

    @AuditAction(action = "run.confirm", description = "确认工具执行", targetType = "run")
    @PostMapping("/{runId}/confirm")
    public org.springframework.http.ResponseEntity<Void> confirm(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long runId,
            @org.springframework.web.bind.annotation.RequestBody ConfirmRequest request) {
        chatApi.confirmRun(user.workspaceId(), user.userId(), runId,
                request == null ? 0 : request.stepId(),
                request != null && request.approve());
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    @GetMapping("/{runId}")
    public RunView get(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long runId) {
        return chatApi.getRun(user.workspaceId(), user.userId(), runId);
    }

    @AuditAction(action = "run.cancel", description = "取消 Agent 运行", targetType = "run")
    @PostMapping("/{runId}/cancel")
    public RunView cancel(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long runId) {
        chatApi.cancelRun(user.workspaceId(), user.userId(), runId);
        return chatApi.getRun(user.workspaceId(), user.userId(), runId);
    }

    @GetMapping(value = "/{runId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long runId,
            @RequestParam(defaultValue = "0") long afterSeq) {
        // 先校验归属，再建 SSE 连接；不存在时抛 NotFoundException 由统一异常处理转 404
        chatApi.getRun(user.workspaceId(), user.userId(), runId);

        SseEmitter emitter = new SseEmitter(0L);
        RunSubscription subscription = chatApi.subscribeRun(user.workspaceId(), user.userId(), runId, afterSeq,
                event -> send(emitter, event));
        emitter.onCompletion(subscription::close);
        emitter.onTimeout(subscription::close);
        emitter.onError(error -> subscription.close());
        return emitter;
    }

    private static void send(SseEmitter emitter, RunStreamEvent event) {
        try {
            String payload = Json.stringify(event.data());
            emitter.send(SseEmitter.event()
                    .id(String.valueOf(event.seq()))
                    .name(event.type())
                    .data(payload));
            if ("run.finished".equals(event.type())) {
                emitter.complete();
            }
        } catch (IOException | RuntimeException e) {
            try {
                emitter.completeWithError(e);
            } catch (RuntimeException ignored) {
                // 连接已经被关闭
            }
        }
    }
}
