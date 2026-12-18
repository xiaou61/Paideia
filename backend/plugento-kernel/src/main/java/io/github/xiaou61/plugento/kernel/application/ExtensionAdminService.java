package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.kernel.api.admin.ExtensionAdminApi;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionView;
import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionKind;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionManifest;
import io.github.xiaou61.plugento.kernel.api.extension.TrustLevel;
import io.github.xiaou61.plugento.kernel.extension.ExtensionManager;
import io.github.xiaou61.plugento.kernel.persistence.ExtensionInstallationMapper;
import io.github.xiaou61.plugento.kernel.persistence.ExtensionInstallationRow;
import io.github.xiaou61.plugento.kernel.tool.ToolRegistry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 扩展管理：把内置扩展与本地插件同步到 extension_installations，并支持启停。 */
@Service
public class ExtensionAdminService implements ExtensionAdminApi {

    private final ExtensionManager extensionManager;
    private final ExtensionInstallationMapper installationMapper;
    private final ToolRegistry toolRegistry;

    public ExtensionAdminService(ExtensionManager extensionManager,
            ExtensionInstallationMapper installationMapper,
            ToolRegistry toolRegistry) {
        this.extensionManager = extensionManager;
        this.installationMapper = installationMapper;
        this.toolRegistry = toolRegistry;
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
