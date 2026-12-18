package io.github.xiaou61.plugento.kernel.api.extension;

import java.util.Collection;

/** 扩展来源槽位契约：本地目录、Git 仓库、企业插件市场等。 */
public interface ExtensionSource {

    Collection<ExtensionManifest> listAvailable();
}
