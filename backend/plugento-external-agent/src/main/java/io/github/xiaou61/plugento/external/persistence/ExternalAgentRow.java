package io.github.xiaou61.plugento.external.persistence;

import java.time.Instant;

/** agent_runtimes 行对象。 */
public class ExternalAgentRow {
    public Long id;
    public Long workspaceId;
    public String runtimeKey;
    public String name;
    public String icon;
    public String category;
    public String description;
    public String protocol;
    public String commandJson;
    public String envJson;
    public String secretEnvEnc;
    public String sandboxMode;
    public String sandboxImage;
    public String permissionMode;
    public Boolean enabled;
    public Instant createdAt;
    public Instant updatedAt;
}
