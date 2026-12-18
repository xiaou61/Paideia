package io.github.xiaou61.plugento.kernel.api.admin;

import java.util.List;

public interface SlotAdminApi {

    List<SlotView> list();

    void bind(long workspaceId, String slot, String extensionId);
}
