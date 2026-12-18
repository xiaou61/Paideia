package io.github.xiaou61.plugento.account.internal.persistence;

import java.time.Instant;

public class UserRow {
    public Long id;
    public String username;
    public String passwordHash;
    public String displayName;
    public String status;
    public Instant createdAt;
    public Instant updatedAt;
}
