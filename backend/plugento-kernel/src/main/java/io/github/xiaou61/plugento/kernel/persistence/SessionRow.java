package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;

/** MyBatis 行对象（用可变普通类，便于回填自增主键与按列名赋值）。 */
public class SessionRow {
    public Long id;
    public Long workspaceId;
    public Long userId;
    public Long agentProfileId;
    public String agentKind;
    public Long externalRuntimeId;
    public String title;
    public Instant createdAt;
    public Instant updatedAt;
}
