package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;

public class ExtensionInstallationRow {
    public Long id;
    public Long workspaceId;
    public String extensionId;
    public String kind;
    public String version;
    public String trustLevel;
    public Boolean enabled;
    public String runtimeState;
    public Long installedBy;
    public String lastError;
    public Instant createdAt;
    public Instant updatedAt;
}
