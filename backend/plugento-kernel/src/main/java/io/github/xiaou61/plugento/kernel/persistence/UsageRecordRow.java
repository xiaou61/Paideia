package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;

public class UsageRecordRow {
    public Long id;
    public Long workspaceId;
    public Long runId;
    public String model;
    public Integer promptTokens;
    public Integer completionTokens;
    public Long latencyMs;
    public Instant createdAt;
}
