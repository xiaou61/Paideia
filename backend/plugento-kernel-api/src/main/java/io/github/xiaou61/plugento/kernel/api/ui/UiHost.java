package io.github.xiaou61.plugento.kernel.api.ui;

/** 插件 UI 宿主槽位契约：声明宿主使用的桥接协议与承载模式。 */
public interface UiHost {

    String protocol();

    String mode();
}
