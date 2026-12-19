package io.github.xiaou61.plugento.kernel.api.chat;

import java.time.Instant;

public record SessionView(long id, String title, Instant createdAt, Instant updatedAt,
        Long agentProfileId, String agentKind, Long externalRuntimeId) {}
