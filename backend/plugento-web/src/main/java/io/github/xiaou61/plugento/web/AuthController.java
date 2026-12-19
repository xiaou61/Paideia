package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AccountApi;
import io.github.xiaou61.plugento.account.api.AuthProperties;
import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.account.api.LoginResult;
import io.github.xiaou61.plugento.account.api.SessionLogin;
import io.github.xiaou61.plugento.account.api.UserView;
import io.github.xiaou61.plugento.common.util.Errors;
import io.github.xiaou61.plugento.kernel.api.admin.AuditLogApi;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    public record LoginRequest(String username, String password) {}

    private final AccountApi accountApi;
    private final AuditLogApi auditLogApi;
    private final AuthProperties authProperties;

    public AuthController(AccountApi accountApi, AuditLogApi auditLogApi, AuthProperties authProperties) {
        this.accountApi = accountApi;
        this.auditLogApi = auditLogApi;
        this.authProperties = authProperties;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResult> login(@RequestBody LoginRequest request, HttpServletRequest http) {
        try {
            SessionLogin session = accountApi.login(request == null ? null : request.username(),
                    request == null ? null : request.password(),
                    WebAuditSupport.clientIp(http), WebAuditSupport.userAgent(http));
            UserView actor = session.user();
            recordAuth("auth.login", "用户登录", actor.workspaceId(), actor.id(), actor.username(),
                    actor.displayName(), actor.role(), 200, true, null,
                    "/api/v1/auth/login", http);
            ResponseCookie cookie = sessionCookie(session.sessionToken(), session.expiresInSeconds());
            return ResponseEntity.ok()
                    .header(HttpHeaders.SET_COOKIE, cookie.toString())
                    .body(new LoginResult(actor, session.expiresInSeconds()));
        } catch (RuntimeException e) {
            String attempted = request == null || request.username() == null
                    ? null : truncate(request.username().trim(), 64);
            recordAuth("auth.login.failed", "用户登录失败", 0L, null, attempted, null, null,
                    401, false, Errors.message(e, 500), "/api/v1/auth/login", http);
            throw e;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest http) {
        String token = readCookie(http);
        AuthenticatedUser principal = null;
        if (token != null) {
            try {
                principal = accountApi.authenticate(token);
            } catch (RuntimeException ignored) {
                // 会话已失效仍允许清理 Cookie
            }
        }
        accountApi.logout(token);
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
        ResponseCookie clear = ResponseCookie.from(authProperties.cookieName(), "")
                .httpOnly(true)
                .secure(authProperties.cookieSecure())
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, clear.toString()).build();
    }

    @GetMapping("/me")
    public UserView me(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser principal) {
        return accountApi.me(principal);
    }

    private ResponseCookie sessionCookie(String token, long maxAgeSeconds) {
        return ResponseCookie.from(authProperties.cookieName(), token)
                .httpOnly(true)
                .secure(authProperties.cookieSecure())
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ofSeconds(Math.max(1, maxAgeSeconds)))
                .build();
    }

    private String readCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (authProperties.cookieName().equals(cookie.getName()) && cookie.getValue() != null
                    && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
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
