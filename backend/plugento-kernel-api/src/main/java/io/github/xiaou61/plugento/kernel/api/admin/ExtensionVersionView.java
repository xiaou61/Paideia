package io.github.xiaou61.plugento.kernel.api.admin;

import java.time.Instant;

/** 已安装扩展的版本历史（用于升级与回滚）。 */
public record ExtensionVersionView(
        long id,
        String version,
        boolean active,
        String manifestJson,
        String packagePath,
        Instant installedAt) {}
