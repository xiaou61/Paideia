package io.github.xiaou61.plugento.kernel.api.admin;

/** 管理端上传 zip 安装扩展。实现位于装配层（需要 McpHost/ToolRegistry）。 */
public interface ExtensionInstallApi {

    ExtensionView installZip(long workspaceId, String fileName, byte[] zipBytes);
}
