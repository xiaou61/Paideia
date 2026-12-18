package io.github.xiaou61.plugento.kernel.api.chat;

import java.time.Instant;

public record MessageView(long id, String role, String content, Long runId, Instant createdAt) {}
