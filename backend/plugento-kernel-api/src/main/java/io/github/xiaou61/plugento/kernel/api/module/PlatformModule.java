package io.github.xiaou61.plugento.kernel.api.module;

/** 可选平台模块在启用时注册为 Spring Bean，向 ModuleRegistry 声明自己。 */
public interface PlatformModule {

    ModuleDescriptor descriptor();
}
