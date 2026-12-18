package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionAdminApi;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionView;
import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionKind;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionManifest;
import io.github.xiaou61.plugento.kernel.api.extension.TrustLevel;
import io.github.xiaou61.plugento.kernel.extension.ExtensionManager;
import io.github.xiaou61.plugento.kernel.api.mcp.McpHost;
import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import io.github.xiaou61.plugento.kernel.persistence.ExtensionConfigMapper;
import io.github.xiaou61.plugento.kernel.persistence.ExtensionConfigRow;
import io.github.xiaou61.plugento.kernel.persistence.ExtensionInstallationMapper;
import io.github.xiaou61.plugento.kernel.persistence.ExtensionInstallationRow;
import io.github.xiaou61.plugento.kernel.security.SecretBox;
import io.github.xiaou61.plugento.kernel.slot.SlotRegistry;
import io.github.xiaou61.plugento.kernel.tool.ToolRegistry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

/** 扩展管理：把内置扩展与本地插件同步到 extension_installations，并支持启停。 */
@Service
public class ExtensionAdminService implements ExtensionAdminApi {

    private final ExtensionManager extensionManager;
    private final ExtensionInstallationMapper installationMapper;
    private final ExtensionConfigMapper configMapper;
    private final ToolRegistry toolRegistry;
    private final SecretBox secretBox;
    private final SlotRegistry slotRegistry;

    public ExtensionAdminService(ExtensionManager extensionManager,
            ExtensionInstallationMapper installationMapper,
            ExtensionConfigMapper configMapper,
            ToolRegistry toolRegistry,
            SecretBox secretBox,
            SlotRegistry slotRegistry) {
        this.extensionManager = extensionManager;
        this.installationMapper = installationMapper;
        this.configMapper = configMapper;
        this.toolRegistry = toolRegistry;
        this.secretBox = secretBox;
        this.slotRegistry = slotRegistry;
    }

    @Override
    @Transactional
    public PageResult<ExtensionView> list(long workspaceId, PageQuery query) {
        Map<String, ExtensionInstallationRow> rows = sync(workspaceId);
        List<ExtensionView> out = new ArrayList<>();
        for (ExtensionManifest manifest : extensionManager.list()) {
            ExtensionInstallationRow row = rows.get(manifest.id());
            if (row == null) {
                continue;
            }
            out.add(toView(manifest, row));
        }
        out.sort(java.util.Comparator.comparing(ExtensionView::id));
        return PageResult.slice(out, query);
    }

    @Override
    @Transactional
    public ExtensionView setEnabled(long workspaceId, String extensionId, boolean enabled) {
        ExtensionManifest manifest = extensionManager.find(extensionId)
                .orElseThrow(() -> new NotFoundException("扩展不存在：" + extensionId));
        Map<String, ExtensionInstallationRow> rows = sync(workspaceId);
        ExtensionInstallationRow row = rows.get(extensionId);
        installationMapper.updateEnabled(row.id, enabled, Instant.now());
        row.enabled = enabled;
        if (manifest.kind() == ExtensionKind.TOOL_PLUGIN) {
            toolRegistry.setEnabled(extensionId, enabled);
        }
        return toView(manifest, row);
    }


    @Override
    @Transactional
    public ExtensionConfigView getConfig(long workspaceId, String extensionId) {
        ExtensionManifest manifest = extensionManager.find(extensionId)
                .orElseThrow(() -> new NotFoundException("扩展不存在：" + extensionId));
        sync(workspaceId);
        ExtensionInstallationRow installation = installationMapper.find(workspaceId, extensionId)
                .orElseThrow(() -> new NotFoundException("扩展尚未安装：" + extensionId));
        List<ExtensionConfigField> fields = parseConfigFields(manifest.configSchemaJson());
        Map<String, ExtensionConfigRow> saved = new LinkedHashMap<>();
        for (ExtensionConfigRow row : configMapper.listByInstallation(installation.id)) {
            saved.put(row.configKey, row);
        }
        Map<String, String> values = new LinkedHashMap<>();
        List<String> configuredSecrets = new ArrayList<>();
        for (ExtensionConfigField field : fields) {
            ExtensionConfigRow row = saved.get(field.key());
            if (!field.secret() && row != null && row.valueEnc != null) {
                try {
                    values.put(field.key(), secretBox.decrypt(row.valueEnc));
                } catch (RuntimeException ignored) {
                    // 密钥轮换后旧密文无法解密时，管理端留空重新配置
                }
            } else if (field.secret() && row != null && row.valueEnc != null && !row.valueEnc.isBlank()) {
                configuredSecrets.add(field.key());
            }
        }
        return new ExtensionConfigView(extensionId, fields, values, configuredSecrets);
    }

    @Override
    @Transactional
    public void saveConfig(long workspaceId, String extensionId, Map<String, String> values) {
        ExtensionManifest manifest = extensionManager.find(extensionId)
                .orElseThrow(() -> new NotFoundException("扩展不存在：" + extensionId));
        sync(workspaceId);
        ExtensionInstallationRow installation = installationMapper.find(workspaceId, extensionId)
                .orElseThrow(() -> new NotFoundException("扩展尚未安装：" + extensionId));
        Map<String, String> incoming = values == null ? Map.of() : values;
        Instant now = Instant.now();
        for (ExtensionConfigField field : parseConfigFields(manifest.configSchemaJson())) {
            if (!incoming.containsKey(field.key())) {
                continue;
            }
            String value = incoming.get(field.key());
            if (value == null) {
                continue;
            }
            if (field.secret() && value.isBlank()) {
                continue;
            }
            ExtensionConfigRow row = new ExtensionConfigRow();
            row.installationId = installation.id;
            row.configKey = field.key();
            row.valueEnc = secretBox.encrypt(value);
            row.isSecret = field.secret();
            row.updatedAt = now;
            configMapper.upsert(row);
        }
    }

    @Override
    public ExtensionLogView logs(long workspaceId, String extensionId, int tail) {
        extensionManager.find(extensionId)
                .orElseThrow(() -> new NotFoundException("扩展不存在：" + extensionId));
        ExtensionInstallationRow installation = installationMapper.find(workspaceId, extensionId).orElse(null);
        int limit = Math.max(1, Math.min(tail, 500));
        List<String> lines = List.of();
        boolean connected = false;
        try {
            McpHost mcpHost = slotRegistry.get(SlotType.MCP_HOST, McpHost.class);
            lines = mcpHost.logs(extensionId, limit);
            connected = mcpHost.isConnected(extensionId);
        } catch (RuntimeException ignored) {
            // MCP Host 槽位不可用时只返回安装状态
        }
        return new ExtensionLogView(
                extensionId,
                installation == null ? "UNKNOWN" : installation.runtimeState,
                installation == null || installation.enabled == null || installation.enabled,
                connected,
                installation == null ? null : installation.lastError,
                lines);
    }

    private static List<ExtensionConfigField> parseConfigFields(String configSchemaJson) {
        if (configSchemaJson == null || configSchemaJson.isBlank()) {
            return List.of();
        }
        List<ExtensionConfigField> fields = new ArrayList<>();
        try {
            JsonNode array = Json.mapper().readTree(configSchemaJson);
            if (array == null || !array.isArray()) {
                return List.of();
            }
            for (JsonNode node : array) {
                String key = text(node, "key");
                if (key == null) {
                    continue;
                }
                String type = text(node, "type");
                String kind = type == null ? "string" : type;
                List<String> options = new ArrayList<>();
                JsonNode optionsNode = node.get("options");
                if (optionsNode != null && optionsNode.isArray()) {
                    for (JsonNode option : optionsNode) {
                        options.add(option.asText());
                    }
                }
                fields.add(new ExtensionConfigField(
                        key,
                        text(node, "label") == null ? key : text(node, "label"),
                        kind,
                        "secret".equals(kind),
                        node.path("required").asBoolean(false),
                        text(node, "description") == null ? "" : text(node, "description"),
                        text(node, "default"),
                        options));
            }
        } catch (RuntimeException ignored) {
            return List.of();
        }
        return fields;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText();
        return text.isBlank() ? null : text;
    }

    private Map<String, ExtensionInstallationRow> sync(long workspaceId) {
        Map<String, ExtensionInstallationRow> rows = installationMapper.listByWorkspace(workspaceId).stream()
                .collect(Collectors.toMap(r -> r.extensionId, Function.identity(), (a, b) -> a));
        Instant now = Instant.now();
        for (ExtensionManifest manifest : extensionManager.list()) {
            if (rows.containsKey(manifest.id())) {
                continue;
            }
            TrustLevel trust = extensionManager.loadedPlugin(manifest.id())
                    .map(ExtensionManager.LoadedPlugin::trustLevel)
                    .orElse(TrustLevel.BUILTIN);
            ExtensionInstallationRow row = new ExtensionInstallationRow();
            row.workspaceId = workspaceId;
            row.extensionId = manifest.id();
            row.kind = manifest.kind().name();
            row.version = manifest.version();
            row.trustLevel = trust.name().toLowerCase();
            row.enabled = true;
            row.runtimeState = "READY";
            row.createdAt = now;
            row.updatedAt = now;
            installationMapper.insert(row);
            rows.put(row.extensionId, row);
        }
        return rows;
    }

    private ExtensionView toView(ExtensionManifest manifest, ExtensionInstallationRow row) {
        TrustLevel trust = extensionManager.loadedPlugin(manifest.id())
                .map(ExtensionManager.LoadedPlugin::trustLevel)
                .orElse(TrustLevel.BUILTIN);
        return new ExtensionView(
                manifest.id(),
                manifest.name(),
                manifest.version(),
                manifest.kind(),
                manifest.description(),
                trust,
                row.enabled == null || row.enabled,
                row.runtimeState == null ? "READY" : row.runtimeState,
                extensionManager.isBuiltin(manifest.id()));
    }
}
