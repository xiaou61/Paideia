package io.github.xiaou61.plugento.kernel.extension;

import io.github.xiaou61.plugento.kernel.api.extension.ExtensionManifest;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** 扩展管理器（Step 1 最小版：登记内置扩展清单；完整生命周期在 Step 3）。 */
@Component
public class ExtensionManager {

    private final Map<String, ExtensionManifest> manifests = new ConcurrentHashMap<>();

    public void register(ExtensionManifest manifest) {
        manifests.put(manifest.id(), manifest);
    }

    public Optional<ExtensionManifest> find(String extensionId) {
        return Optional.ofNullable(manifests.get(extensionId));
    }

    public Collection<ExtensionManifest> list() {
        return Map.copyOf(manifests).values();
    }
}
