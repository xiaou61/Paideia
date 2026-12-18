package io.github.xiaou61.plugento.kernel.api.admin;

import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;

public interface ExtensionAdminApi {

    PageResult<ExtensionView> list(long workspaceId, PageQuery query);

    ExtensionView setEnabled(long workspaceId, String extensionId, boolean enabled);
}
