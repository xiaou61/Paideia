package io.github.xiaou61.plugento.account.internal.persistence;

import java.time.Instant;

public class MembershipRow {
    public Long id;
    public Long workspaceId;
    public Long userId;
    public String role;
    public Instant createdAt;
}
