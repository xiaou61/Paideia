package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;

public class AgentProfileRow {
    public Long id;
    public Long workspaceId;
    public String name;
    public String description;
    public String systemPrompt;
    public Long modelProfileId;
    public Boolean isDefault;
    public Boolean enabled;
    public Instant createdAt;
    public Instant updatedAt;
}
