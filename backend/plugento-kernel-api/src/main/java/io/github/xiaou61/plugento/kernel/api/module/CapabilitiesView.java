package io.github.xiaou61.plugento.kernel.api.module;

import java.util.List;
import java.util.Set;

/** GET /api/v1/capabilities 的返回：已启用模块贡献的能力集合与模块列表。 */
public record CapabilitiesView(Set<String> capabilities, List<ModuleView> modules) {

    public CapabilitiesView {
        capabilities = capabilities == null ? Set.of() : Set.copyOf(capabilities);
        modules = modules == null ? List.of() : List.copyOf(modules);
    }
}
