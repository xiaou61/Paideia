package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AccountApi;
import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.account.api.LoginResult;
import io.github.xiaou61.plugento.account.api.UserView;
import io.github.xiaou61.plugento.common.util.Errors;
import io.github.xiaou61.plugento.kernel.api.admin.AuditLogApi;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    public record LoginRequest(String username, String password) {}

    public record RefreshRequest(String refreshToken) {}

    private final AccountApi accountApi;
    private final AuditLogApi auditLogApi;

    public AuthController(AccountApi accountApi, AuditLogApi auditLogApi) {
        this.accountApi = accountApi;
        this.auditLogApi = auditLogApi;
    }

    @PostMapping("/login")
    public LoginResult login(@RequestBody LoginRequest request, HttpServletRequest http) {
        try {
            LoginResult result = accountApi.login(request == null ? null : request.username(),
                    request == null ? null : request.password());
            UserView actor = result.user();
            recordAuth("auth.login", "用户登录", actor.workspaceId(), actor.id(), actor.username(),
                    actor.displayName(), actor.role(), 200, true, null,
                    "/api/v1/auth/login", http);
            return result;
        } catch (RuntimeException e) {
            String attempted = request == null || request.username() == null
                    ? null : truncate(request.username().trim(), 64);
            recordAuth("auth.login.failed", "用户登录失败", 0L, null, attempted, null, null,
                    401, false, Errors.message(e, 500), "/api/v1/auth/login", http);
            throw e;
        }
    }

    @PostMapping("/refresh")
    public LoginResult refresh(@RequestBody RefreshRequest request, HttpServletRequest http) {
        try {
            LoginResult result = accountApi.refresh(request == null ? null : request.refreshToken());
            UserView actor = result.user();
            recordAuth("auth.refresh", "刷新登录令牌", actor.workspaceId(), actor.id(), actor.username(),
                    actor.displayName(), actor.role(), 200, true, null,
                    "/api/v1/auth/refresh", http);
            return result;
        } catch (RuntimeException e) {
            recordAuth("auth.refresh.failed", "刷新登录令牌失败", 0L, null, null, null, null,
                    401, false, Errors.message(e, 500), "/api/v1/auth/refresh", http);
            throw e;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody(required = false) RefreshRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            HttpServletRequest http) {
        AuthenticatedUser principal = null;
        if (authorization != null && authorization.startsWith("Bearer ")) {
            try {
                principal = accountApi.authenticate(authorization.substring(7).trim());
            } catch (RuntimeException ignored) {
                // 令牌已失效也允许继续执行登出清理
            }
        }
        accountApi.logout(request == null ? null : request.refreshToken());
        if (principal != null) {
            UserView actor = null;
            try {
                actor = accountApi.me(principal);
            } catch (RuntimeException ignored) {
                // 账号信息读取失败时仍记录操作者 ID 与角色
            }
            recordAuth("auth.logout", "退出登录", principal.workspaceId(), principal.userId(),
                    actor == null ? null : actor.username(),
                    actor == null ? null : actor.displayName(),
                    principal.role(), 204, true, null, "/api/v1/auth/logout", http);
        } else {
            recordAuth("auth.logout", "退出登录", 0L, null, null, null, null,
                    204, true, null, "/api/v1/auth/logout", http);
        }
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public UserView me(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser principal) {
        return accountApi.me(principal);
    }

    private void recordAuth(String action, String description, long workspaceId, Long actorId,
            String username, String displayName, String role, int statusCode, boolean success,
            String errorMessage, String path, HttpServletRequest http) {
        try {
            auditLogApi.record(new AuditLogApi.AuditLogEntry(
                    workspaceId, actorId, username, displayName, role,
                    action, description, "POST", path, "user",
                    actorId == null ? null : String.valueOf(actorId),
                    statusCode, success, errorMessage,
                    WebAuditSupport.requestJson(http), null,
                    WebAuditSupport.clientIp(http), WebAuditSupport.userAgent(http)));
        } catch (RuntimeException ignored) {
            // 审计写入失败不影响认证流程
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
