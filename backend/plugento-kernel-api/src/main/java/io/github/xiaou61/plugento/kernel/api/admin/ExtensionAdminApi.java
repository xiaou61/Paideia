package io.github.xiaou61.plugento.kernel.api.admin;

import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.util.List;
import java.util.Map;

public interface ExtensionAdminApi {

    record ExtensionConfigField(
            String key,
            String label,
            String type,
            boolean secret,
            boolean required,
            String description,
            String defaultValue,
            List<String> options) {
        public ExtensionConfigField {
            options = options == null ? List.of() : List.copyOf(options);
        }
    }

    record ExtensionConfigView(
            String extensionId,
            List<ExtensionConfigField> fields,
            Map<String, String> values,
            List<String> configuredSecrets) {}

    record ExtensionLogView(
            String extensionId,
            String runtimeState,
            boolean enabled,
            boolean connected,
            String lastError,
            List<String> lines) {}

    PageResult<ExtensionView> list(long workspaceId, PageQuery query);

    ExtensionView setEnabled(long workspaceId, String extensionId, boolean enabled);

    ExtensionConfigView getConfig(long workspaceId, String extensionId);

    void saveConfig(long workspaceId, String extensionId, Map<String, String> values);

    ExtensionLogView logs(long workspaceId, String extensionId, int tail);
}
