package io.github.xiaou61.plugento.install;

import io.github.xiaou61.plugento.builtin.mcp.McpToolProvider;
import io.github.xiaou61.plugento.builtin.mcp.StdioMcpHost;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionInstallApi;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionView;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionKind;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionManifest;
import io.github.xiaou61.plugento.kernel.api.extension.TrustLevel;
import io.github.xiaou61.plugento.kernel.api.mcp.McpServerSpec;
import io.github.xiaou61.plugento.kernel.extension.ExtensionManager;
import io.github.xiaou61.plugento.kernel.persistence.ExtensionInstallationMapper;
import io.github.xiaou61.plugento.kernel.persistence.ExtensionInstallationRow;
import io.github.xiaou61.plugento.kernel.tool.ToolRegistry;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** 管理端 zip 安装：安全解压到 extensions.install-dir/<id>/，登记扩展并注册工具提供者。 */
@Service
public class ExtensionInstallService implements ExtensionInstallApi {

    private static final long MAX_ZIP_SIZE = 20L * 1024 * 1024;

    private final ExtensionManager extensionManager;
    private final ExtensionInstallationMapper installationMapper;
    private final ToolRegistry toolRegistry;
    private final StdioMcpHost mcpHost;
    private final Path artifactsRoot;

    public ExtensionInstallService(ExtensionManager extensionManager,
            ExtensionInstallationMapper installationMapper,
            ToolRegistry toolRegistry,
            StdioMcpHost mcpHost,
            @Value("${plugento.files.artifacts-dir:data/artifacts}") String artifactsDir) {
        this.extensionManager = extensionManager;
        this.installationMapper = installationMapper;
        this.toolRegistry = toolRegistry;
        this.mcpHost = mcpHost;
        this.artifactsRoot = Path.of(artifactsDir).toAbsolutePath().normalize();
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public ExtensionView installZip(long workspaceId, String fileName, byte[] zipBytes) {
        if (zipBytes == null || zipBytes.length == 0) {
            throw new IllegalArgumentException("zip 文件为空");
        }
        if (zipBytes.length > MAX_ZIP_SIZE) {
            throw new IllegalArgumentException("zip 文件超过 20MB 上限");
        }
        if (fileName == null || !fileName.toLowerCase().endsWith(".zip")) {
            throw new IllegalArgumentException("只接受 .zip 插件包");
        }
        Path temp = null;
        try {
            temp = Files.createTempDirectory("plugento-ext-");
            unzipSafely(zipBytes, temp);
            Path pluginRoot = temp;
            if (!Files.isRegularFile(pluginRoot.resolve("plugin.json"))) {
                try (var dirs = Files.list(temp)) {
                    pluginRoot = dirs.filter(Files::isDirectory)
                            .filter(dir -> Files.isRegularFile(dir.resolve("plugin.json")))
                            .findFirst()
                            .orElseThrow(() -> new IllegalArgumentException("zip 根目录缺少 plugin.json"));
                }
            }
            ExtensionManager.LoadedPlugin candidate = extensionManager.loadPluginDirectory(pluginRoot);
            String extensionId = candidate.manifest().id();
            Path target = Path.of(extensionManager.installDir()).toAbsolutePath().normalize().resolve(extensionId);
            if (Files.exists(target)) {
                deleteRecursively(target);
            }
            Files.createDirectories(target.getParent());
            copyDirectory(pluginRoot, target);
            ExtensionManager.LoadedPlugin plugin = extensionManager.loadPluginDirectory(target);
            if (plugin.manifest().kind() == ExtensionKind.TOOL_PLUGIN && plugin.runtime() != null) {
                ExtensionManager.PluginRuntime runtime = plugin.runtime();
                String command = runtime.command().get(0);
                var args = runtime.command().size() > 1
                        ? runtime.command().subList(1, runtime.command().size())
                        : java.util.List.<String>of();
                String cwd = plugin.directory().resolve(runtime.cwd()).normalize().toString();
                Map<String, String> env = new LinkedHashMap<>();
                env.put("PLUGENTO_ARTIFACT_DIR", artifactsRoot.toString());
                toolRegistry.register(extensionId, plugin.trustLevel(),
                        new McpToolProvider(mcpHost,
                                new McpServerSpec(extensionId, command, args, cwd, env, runtime.timeoutSeconds()),
                                extensionId));
            }
            Instant now = Instant.now();
            ExtensionInstallationRow row = installationMapper.find(workspaceId, extensionId).orElse(null);
            if (row == null) {
                row = new ExtensionInstallationRow();
                row.workspaceId = workspaceId;
                row.extensionId = extensionId;
                row.kind = plugin.manifest().kind().name();
                row.version = plugin.manifest().version();
                row.trustLevel = plugin.trustLevel().name().toLowerCase();
                row.enabled = true;
                row.runtimeState = "READY";
                row.createdAt = now;
                row.updatedAt = now;
                installationMapper.insert(row);
            }
            return new ExtensionView(extensionId, plugin.manifest().name(), plugin.manifest().version(),
                    plugin.manifest().kind(), plugin.manifest().description(), plugin.trustLevel(),
                    true, "READY", false);
        } catch (IOException e) {
            throw new IllegalStateException("安装插件失败：" + e.getMessage(), e);
        } finally {
            if (temp != null) {
                deleteRecursively(temp);
            }
        }
    }

    private static void unzipSafely(byte[] zipBytes, Path targetDir) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                Path dest = targetDir.resolve(entry.getName()).normalize();
                if (!dest.startsWith(targetDir)) {
                    throw new IllegalArgumentException("zip 包含非法路径：" + entry.getName());
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(dest);
                } else {
                    Files.createDirectories(dest.getParent());
                    Files.copy(zip, dest, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static void copyDirectory(Path source, Path target) throws IOException {
        try (var walk = Files.walk(source)) {
            for (Path path : walk.toList()) {
                Path dest = target.resolve(source.relativize(path).toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(dest);
                } else {
                    Files.createDirectories(dest.getParent());
                    Files.copy(path, dest, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static void deleteRecursively(Path path) {
        try (var walk = Files.walk(path)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // 清理失败不阻塞
                }
            });
        } catch (IOException ignored) {
            // 清理失败不阻塞
        }
    }
}
