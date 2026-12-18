package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AccountApi;
import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.account.api.LoginResult;
import io.github.xiaou61.plugento.account.api.UserView;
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

    public AuthController(AccountApi accountApi) {
        this.accountApi = accountApi;
    }

    @PostMapping("/login")
    public LoginResult login(@RequestBody LoginRequest request) {
        return accountApi.login(request == null ? null : request.username(),
                request == null ? null : request.password());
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
