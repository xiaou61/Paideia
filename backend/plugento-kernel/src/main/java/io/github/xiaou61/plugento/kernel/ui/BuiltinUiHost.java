package io.github.xiaou61.plugento.kernel.ui;

import io.github.xiaou61.plugento.kernel.api.ui.UiHost;
import org.springframework.stereotype.Component;

/** 默认插件 UI 宿主：管理端通过 iframe 加载插件 UI，并使用 plugin-ui/v1 postMessage 协议通信。 */
@Component
public class BuiltinUiHost implements UiHost {

    @Override
    public String protocol() {
        return "plugin-ui/v1";
    }

    @Override
    public String mode() {
        return "iframe";
    }
}
