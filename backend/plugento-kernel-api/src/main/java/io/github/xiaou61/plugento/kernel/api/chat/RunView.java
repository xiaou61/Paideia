package io.github.xiaou61.plugento.kernel.api.chat;

import java.time.Instant;

public record RunView(
        long id,
        long sessionId,
        String status,
        Long promptTokens,
        Long completionTokens,
        String errorCode,
        String errorMessage,
        Instant startedAt,
        Instant finishedAt) {}
