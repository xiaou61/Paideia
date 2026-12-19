package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;

public class AuditLogRow {
    public Long id;
    public Long workspaceId;
    public Long actorId;
    public String actorUsername;
    public String actorDisplayName;
    public String actorRole;
    public String action;
    public String description;
    public String httpMethod;
    public String path;
    public String requestJson;
    public String changesJson;
    public String targetType;
    public String targetId;
    public Integer statusCode;
    public Boolean success;
    public String errorMessage;
    public String ip;
    public String userAgent;
    public Instant createdAt;
}
