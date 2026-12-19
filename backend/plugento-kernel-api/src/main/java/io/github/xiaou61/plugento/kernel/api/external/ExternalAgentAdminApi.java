package io.github.xiaou61.plugento.kernel.api.external;

import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 管理端外部 Agent 连接器配置端口；模块关闭时无实现 Bean。 */
public interface ExternalAgentAdminApi {

    record View(
            long id,
            String runtimeKey,
            String name,
            String icon,
            String category,
            String description,
            String protocol,
            List<String> command,
            String sandboxMode,
            String sandboxImage,
            String permissionMode,
            Map<String, String> env,
            List<String> secretKeys,
            boolean enabled,
            Instant createdAt,
            Instant updatedAt) {}

    record Input(
            String runtimeKey,
            String name,
            String icon,
            String category,
            String description,
            String protocol,
            List<String> command,
            String sandboxMode,
            String sandboxImage,
            String permissionMode,
            Map<String, String> env,
            Map<String, String> secretEnv,
            Boolean enabled) {}

    record Template(
            String key,
            String name,
            String icon,
            String category,
            String description,
            String protocol,
            List<String> command,
            String sandboxMode,
            String sandboxImage,
            String permissionMode,
            Map<String, String> env) {}

    record Status(
            boolean enabled,
            List<String> sandboxModes,
            List<String> permissionModes,
            String defaultSandboxMode,
            String dockerNetwork) {}

    Status status();

    List<Template> templates();

    View installTemplate(long workspaceId, String templateKey);

    PageResult<View> list(long workspaceId, PageQuery query);

    View create(long workspaceId, Input input);

    View update(long workspaceId, long id, Input input);

    void delete(long workspaceId, long id);
}
