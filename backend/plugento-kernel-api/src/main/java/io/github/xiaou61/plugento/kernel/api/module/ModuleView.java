package io.github.xiaou61.plugento.kernel.api.module;

import java.util.List;

/** 对外展示的已启用模块信息。 */
public record ModuleView(String id, String name, String description, List<String> capabilities, List<String> adminMenus) {

    public ModuleView {
        capabilities = capabilities == null ? List.of() : List.copyOf(capabilities);
        adminMenus = adminMenus == null ? List.of() : List.copyOf(adminMenus);
    }
}
