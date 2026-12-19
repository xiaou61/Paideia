package io.github.xiaou61.plugento.kernel.module;

import io.github.xiaou61.plugento.kernel.api.module.CapabilitiesView;
import io.github.xiaou61.plugento.kernel.api.module.ModuleCatalog;
import io.github.xiaou61.plugento.kernel.api.module.ModuleDescriptor;
import io.github.xiaou61.plugento.kernel.api.module.ModuleView;
import io.github.xiaou61.plugento.kernel.api.module.PlatformModule;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.stereotype.Component;

/**
 * 可选平台模块注册表：只收集当前启用的 PlatformModule Bean，校验 id 唯一与依赖完整，
 * 对外提供能力清单（GET /api/v1/capabilities），前端据此渲染菜单与入口。
 */
@Component
public class ModuleRegistry implements ModuleCatalog {

    private final Map<String, ModuleDescriptor> descriptors = new LinkedHashMap<>();
    private final CapabilitiesView view;

    public ModuleRegistry(List<PlatformModule> modules) {
        for (PlatformModule module : modules) {
            ModuleDescriptor descriptor = module.descriptor();
            if (descriptors.putIfAbsent(descriptor.id(), descriptor) != null) {
                throw new IllegalStateException("重复的平台模块 id：" + descriptor.id());
            }
        }
        for (ModuleDescriptor descriptor : descriptors.values()) {
            for (String required : descriptor.requires()) {
                if (!descriptors.containsKey(required)) {
                    throw new IllegalStateException(
                            "模块 " + descriptor.id() + " 依赖的模块未启用：" + required);
                }
            }
        }
        Set<String> capabilities = new TreeSet<>();
        List<ModuleView> views = new ArrayList<>();
        descriptors.values().stream()
                .sorted(Comparator.comparing(ModuleDescriptor::id))
                .forEach(descriptor -> {
                    capabilities.addAll(descriptor.capabilities());
                    views.add(new ModuleView(descriptor.id(), descriptor.name(), descriptor.description(),
                            descriptor.capabilities(), descriptor.adminMenus()));
                });
        this.view = new CapabilitiesView(capabilities, views);
    }

    @Override
    public CapabilitiesView view() {
        return view;
    }

    @Override
    public boolean hasCapability(String capability) {
        return view.capabilities().contains(capability);
    }
}
