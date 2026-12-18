package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;

public class FileRow {
    public Long id;
    public Long workspaceId;
    public Long sessionId;
    public Long runId;
    public String kind;
    public String name;
    public String mimeType;
    public Long size;
    public String sha256;
    public String storageKey;
    public Instant createdAt;
}
