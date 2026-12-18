package io.github.xiaou61.plugento.kernel.api.admin;

import java.util.List;

/** 管理端上传 zip 安装扩展、查看版本历史与回滚。实现位于装配层（需要 McpHost/ToolRegistry）。 */
public interface ExtensionInstallApi {

    ExtensionView installZip(long workspaceId, String fileName, byte[] zipBytes);

    List<ExtensionVersionView> listVersions(long workspaceId, String extensionId);

    ExtensionView rollback(long workspaceId, String extensionId, String version);
}
