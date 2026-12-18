package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AccountApi;
import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.account.api.LoginResult;
import io.github.xiaou61.plugento.account.api.UserView;
import io.github.xiaou61.plugento.kernel.api.admin.AuditLogApi;
import jakarta.servlet.http.HttpServletRequest;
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

    public record RefreshRequest(String refreshToken) {}

    private final AccountApi accountApi;
    private final AuditLogApi auditLogApi;

    public AuthController(AccountApi accountApi, AuditLogApi auditLogApi) {
        this.accountApi = accountApi;
        this.auditLogApi = auditLogApi;
    }

    @PostMapping("/login")
    public LoginResult login(@RequestBody LoginRequest request, HttpServletRequest http) {
        LoginResult result = accountApi.login(request == null ? null : request.username(),
                request == null ? null : request.password());
        try {
            UserView actor = result.user();
            auditLogApi.record(new AuditLogApi.AuditLogEntry(
                    actor.workspaceId(), actor.id(), actor.username(), actor.displayName(), actor.role(),
                    "auth.login", "用户登录", "POST", "/api/v1/auth/login", "user",
                    String.valueOf(actor.id()), 200, true, null,
                    WebAuditSupport.clientIp(http), WebAuditSupport.userAgent(http)));
        } catch (RuntimeException ignored) {
            // 审计写入失败不影响登录本身
        }
        return result;
    }

    @PostMapping("/refresh")
    public LoginResult refresh(@RequestBody RefreshRequest request) {
        return accountApi.refresh(request == null ? null : request.refreshToken());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody(required = false) RefreshRequest request) {
        accountApi.logout(request == null ? null : request.refreshToken());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public UserView me(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser principal) {
        return accountApi.me(principal);
    }
}
