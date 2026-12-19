package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;

public class AgentProfileRow {
    public Long id;
    public Long workspaceId;
    public String name;
    public String icon;
    public String description;
    public String category;
    public String runtimeKind;
    public String systemPrompt;
    public Long modelProfileId;
    public String skillKeysJson;
    public Boolean isDefault;
    public Boolean enabled;
    public Instant createdAt;
    public Instant updatedAt;
}
