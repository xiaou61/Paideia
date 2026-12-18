package io.github.xiaou61.plugento.sdk;

import io.github.xiaou61.plugento.kernel.api.extension.ExtensionManifest;
import java.util.List;

/** Java 扩展入口：声明 manifest 与可替换槽位实现。 */
public interface PlugentoExtension {

    ExtensionManifest manifest();

    default List<SlotRegistration> slots() {
        return List.of();
    }
}
