package io.github.xiaou61.plugento.kernel.api.admin;

import java.util.List;

public interface ExtensionAdminApi {

    List<ExtensionView> list(long workspaceId);

    ExtensionView setEnabled(long workspaceId, String extensionId, boolean enabled);
}
