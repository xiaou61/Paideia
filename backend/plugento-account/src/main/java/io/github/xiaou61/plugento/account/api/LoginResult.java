package io.github.xiaou61.plugento.account.api;

public record LoginResult(
        String accessToken,
        String refreshToken,
        long expiresInSeconds,
        UserView user) {}
