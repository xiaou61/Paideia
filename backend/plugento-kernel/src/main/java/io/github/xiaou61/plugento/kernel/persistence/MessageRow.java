package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;

public class MessageRow {
    public Long id;
    public Long sessionId;
    public String role;
    public String content;
    public Long runId;
    public Instant createdAt;
}
