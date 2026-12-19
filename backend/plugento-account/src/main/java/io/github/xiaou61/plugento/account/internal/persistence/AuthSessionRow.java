package io.github.xiaou61.plugento.account.internal.persistence;

import java.time.Instant;

public class AuthSessionRow {
    public Long id;
    public Long userId;
    public Long workspaceId;
    public String tokenHash;
    public Instant createdAt;
    public Instant lastSeenAt;
    public Instant expiresAt;
    public Instant revokedAt;
    public String ip;
    public String userAgent;
}
