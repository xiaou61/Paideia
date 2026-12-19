package io.github.xiaou61.plugento.kernel.api.module;

/** 可选模块能力目录端口：Web 层只依赖该端口读取已启用模块能力。 */
public interface ModuleCatalog {

    CapabilitiesView view();

    boolean hasCapability(String capability);
}
