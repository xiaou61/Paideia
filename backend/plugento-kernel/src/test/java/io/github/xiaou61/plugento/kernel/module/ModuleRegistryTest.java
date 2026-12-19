package io.github.xiaou61.plugento.kernel.module;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.xiaou61.plugento.kernel.api.module.ModuleDescriptor;
import io.github.xiaou61.plugento.kernel.api.module.ModuleView;
import io.github.xiaou61.plugento.kernel.api.module.PlatformModule;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ModuleRegistryTest {

    private static PlatformModule module(String id, List<String> capabilities, List<String> requires) {
        return () -> new ModuleDescriptor(id, id, "", capabilities, List.of(), requires);
    }

    @Test
    @DisplayName("汇总已启用模块的能力与视图，按 id 排序")
    void aggregatesCapabilitiesAndModules() {
        ModuleRegistry registry = new ModuleRegistry(List.of(
                module("b-module", List.of("cap-b", "shared"), List.of("a-module")),
                module("a-module", List.of("cap-a", "shared"), List.of())));
        assertThat(registry.view().capabilities()).containsExactlyInAnyOrder("cap-a", "cap-b", "shared");
        assertThat(registry.view().modules()).extracting(ModuleView::id).containsExactly("a-module", "b-module");
        assertThat(registry.hasCapability("cap-b")).isTrue();
        assertThat(registry.hasCapability("missing")).isFalse();
    }

    @Test
    @DisplayName("重复模块 id 启动失败")
    void rejectsDuplicateModuleIds() {
        assertThatThrownBy(() -> new ModuleRegistry(List.of(
                module("dup", List.of(), List.of()), module("dup", List.of(), List.of()))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("重复");
    }

    @Test
    @DisplayName("依赖的模块未启用时启动失败")
    void rejectsMissingDependency() {
        assertThatThrownBy(() -> new ModuleRegistry(List.of(
                module("needs", List.of(), List.of("missing-module")))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("未启用");
    }

    @Test
    @DisplayName("没有任何可选模块时能力清单为空")
    void emptyRegistryHasNoCapabilities() {
        ModuleRegistry registry = new ModuleRegistry(List.of());
        assertThat(registry.view().capabilities()).isEmpty();
        assertThat(registry.view().modules()).isEmpty();
    }
}
