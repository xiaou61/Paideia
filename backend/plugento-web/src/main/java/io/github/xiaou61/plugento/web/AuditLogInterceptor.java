package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AccountApi;
import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.account.api.UserView;
import io.github.xiaou61.plugento.common.util.AuditChanges;
import io.github.xiaou61.plugento.common.util.Errors;
import io.github.xiaou61.plugento.kernel.api.admin.AuditLogApi;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/** 统一记录所有带 {@link AuditAction} 的写操作；记录失败不影响业务请求本身。 */
@Component
public class AuditLogInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(AuditLogInterceptor.class);

    private final AuditLogApi auditLogApi;
    private final AccountApi accountApi;

    public AuditLogInterceptor(AuditLogApi auditLogApi, AccountApi accountApi) {
        this.auditLogApi = auditLogApi;
        this.accountApi = accountApi;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
            Object handler, Exception ex) {
        // 无论是否命中注解都清理当前线程的变更采集，避免线程复用时串数据
        Map<String, Map<String, Object>> changes = AuditChanges.drain();
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return;
        }
        AuditAction annotation = handlerMethod.getMethodAnnotation(AuditAction.class);
        if (annotation == null) {
            return;
        }
        Object principalAttr = request.getAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE);
        if (!(principalAttr instanceof AuthenticatedUser principal)) {
            return;
        }
        try {
            UserView actor = null;
            try {
                actor = accountApi.me(principal);
            } catch (RuntimeException ignored) {
                // 账号信息读取失败时仍记录操作者 ID 与角色
            }
            boolean success = ex == null && response.getStatus() < 400;
            auditLogApi.record(new AuditLogApi.AuditLogEntry(
                    principal.workspaceId(),
                    principal.userId(),
                    actor == null ? null : actor.username(),
                    actor == null ? null : actor.displayName(),
                    principal.role(),
                    annotation.action(),
                    annotation.description(),
                    request.getMethod(),
                    request.getRequestURI(),
                    annotation.targetType().isBlank() ? null : annotation.targetType(),
                    WebAuditSupport.targetId(request),
                    response.getStatus(),
                    success,
                    WebAuditSupport.errorMessage(ex),
                    WebAuditSupport.requestJson(request),
                    WebAuditSupport.changesJson(changes),
                    WebAuditSupport.clientIp(request),
                    WebAuditSupport.userAgent(request)));
        } catch (RuntimeException e) {
            log.warn("记录操作日志失败：{}", Errors.message(e, 300));
        }
    }
}
