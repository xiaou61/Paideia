package io.github.xiaou61.plugento.account.internal.persistence;

import java.time.Instant;

public class RefreshTokenRow {
    public Long id;
    public Long userId;
    public String tokenHash;
    public String familyId;
    public Instant expiresAt;
    public Instant revokedAt;
    public Instant createdAt;
}
