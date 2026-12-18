package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;

public class CapabilityBindingRow {
    public Long id;
    public Long workspaceId;
    public String slot;
    public String extensionId;
    public Integer priority;
    public Boolean enabled;
    public Instant createdAt;
}
