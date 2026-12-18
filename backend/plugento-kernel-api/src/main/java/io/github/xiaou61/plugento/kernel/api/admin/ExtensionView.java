package io.github.xiaou61.plugento.kernel.api.admin;

import io.github.xiaou61.plugento.kernel.api.extension.ExtensionKind;
import io.github.xiaou61.plugento.kernel.api.extension.TrustLevel;

public record ExtensionView(
        String id,
        String name,
        String version,
        ExtensionKind kind,
        String description,
        TrustLevel trustLevel,
        boolean enabled,
        String runtimeState,
        boolean builtin) {}
