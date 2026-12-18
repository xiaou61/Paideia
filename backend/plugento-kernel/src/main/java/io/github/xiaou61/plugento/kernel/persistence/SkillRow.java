package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;

public class SkillRow {
    public Long id;
    public Long workspaceId;
    public String extensionId;
    public String skillKey;
    public String name;
    public String description;
    public String promptMd;
    public Boolean enabled;
    public Instant createdAt;
}
