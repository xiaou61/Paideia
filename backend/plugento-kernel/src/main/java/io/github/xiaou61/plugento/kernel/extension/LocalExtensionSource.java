package io.github.xiaou61.plugento.kernel.extension;

import io.github.xiaou61.plugento.kernel.api.extension.ExtensionManifest;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionSource;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

/** 默认扩展来源：本地 plugins 目录 + 已安装扩展（由 ExtensionManager 维护）。 */
@Component
public class LocalExtensionSource implements ExtensionSource {

    private final ExtensionManager extensionManager;

    public LocalExtensionSource(ExtensionManager extensionManager) {
        this.extensionManager = extensionManager;
    }

    @Override
    public Collection<ExtensionManifest> listAvailable() {
        return List.copyOf(extensionManager.list());
    }
}
