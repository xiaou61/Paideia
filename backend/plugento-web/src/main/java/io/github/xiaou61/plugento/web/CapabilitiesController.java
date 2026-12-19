package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.kernel.api.module.CapabilitiesView;
import io.github.xiaou61.plugento.kernel.api.module.ModuleCatalog;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 已启用可选模块的能力清单：前端据此决定显示哪些菜单与入口。 */
@RestController
@RequestMapping("/api/v1/capabilities")
public class CapabilitiesController {

    private final ModuleCatalog moduleCatalog;

    public CapabilitiesController(ModuleCatalog moduleCatalog) {
        this.moduleCatalog = moduleCatalog;
    }

    @GetMapping
    public CapabilitiesView capabilities() {
        return moduleCatalog.view();
    }
}
