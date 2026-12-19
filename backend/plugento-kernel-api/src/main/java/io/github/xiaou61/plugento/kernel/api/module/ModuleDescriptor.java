package io.github.xiaou61.plugento.kernel.api.module;

import java.util.List;

/** 可选平台模块的声明：标识、展示信息、能力清单、管理端菜单与依赖的其他模块 id。 */
public record ModuleDescriptor(
        String id,
        String name,
        String description,
        List<String> capabilities,
        List<String> adminMenus,
        List<String> requires) {

    public ModuleDescriptor {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("模块 id 不能为空");
        }
        name = name == null || name.isBlank() ? id : name;
        description = description == null ? "" : description;
        capabilities = capabilities == null ? List.of() : List.copyOf(capabilities);
        adminMenus = adminMenus == null ? List.of() : List.copyOf(adminMenus);
        requires = requires == null ? List.of() : List.copyOf(requires);
    }
}
