package io.github.xiaou61.plugento.kernel.extension;

import io.github.xiaou61.plugento.kernel.api.extension.ExtensionKind;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionManifest;
import io.github.xiaou61.plugento.kernel.api.extension.TrustLevel;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 扩展管理器：Step 2 负责登记内置扩展描述与加载 {@code plugins/<id>/plugin.json}；
 * 完整的安装 / 配置 / 启停生命周期在 Step 3 接入数据库。
 */
@Component
public class ExtensionManager {

    public record PluginRuntime(String type, List<String> command, String cwd, int timeoutSeconds) {}

    public record PluginSkill(String pluginId, String key, String name, String description, String prompt) {}

    public record LoadedPlugin(
            ExtensionManifest manifest,
            TrustLevel trustLevel,
            PluginRuntime runtime,
            List<PluginSkill> skills,
            Path directory) {}

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]*$");
    private static final String API_VERSION = "plugento/v1";

    private final Map<String, ExtensionManifest> manifests = new ConcurrentHashMap<>();
    private final Map<String, LoadedPlugin> plugins = new ConcurrentHashMap<>();
    private final String extensionsDir;
    private final String installDir;

    public ExtensionManager(@Value("${plugento.extensions.dir:plugins}") String extensionsDir,
            @Value("${plugento.extensions.install-dir:data/extensions}") String installDir) {
        this.extensionsDir = extensionsDir;
        this.installDir = installDir;
    }

    public void register(ExtensionManifest manifest) {
        manifests.put(manifest.id(), manifest);
    }

    public Optional<ExtensionManifest> find(String extensionId) {
        return Optional.ofNullable(manifests.get(extensionId));
    }

    public Collection<ExtensionManifest> list() {
        return Map.copyOf(manifests).values();
    }

    /** 扫描配置的插件目录与安装目录（每个子目录一个 plugin.json；下划线开头是模板目录跳过）。 */
    public List<LoadedPlugin> loadPlugins() {
        List<LoadedPlugin> loaded = new ArrayList<>();
        for (String rootDir : List.of(extensionsDir, installDir)) {
            Path root = Path.of(rootDir).toAbsolutePath().normalize();
            if (!Files.isDirectory(root)) {
                continue;
            }
            try (Stream<Path> dirs = Files.list(root)) {
                for (Path dir : dirs.filter(Files::isDirectory).sorted().toList()) {
                    if (dir.getFileName().toString().startsWith("_")) {
                        continue;
                    }
                    Path manifestFile = dir.resolve("plugin.json");
                    if (!Files.isRegularFile(manifestFile)) {
                        continue;
                    }
                    loaded.add(loadPluginDirectory(dir));
                }
            } catch (IOException e) {
                throw new IllegalStateException("扫描插件目录失败：" + root, e);
            }
        }
        return loaded;
    }

    /** 读取一个插件目录的 plugin.json 并登记（重复 id 以最后一次为准）。 */
    public LoadedPlugin loadPluginDirectory(Path dir) {
        Path absolute = dir.toAbsolutePath().normalize();
        Path manifestFile = absolute.resolve("plugin.json");
        if (!Files.isRegularFile(manifestFile)) {
            throw new IllegalArgumentException("目录缺少 plugin.json：" + absolute);
        }
        LoadedPlugin plugin = parsePlugin(absolute, manifestFile);
        plugins.put(plugin.manifest().id(), plugin);
        manifests.put(plugin.manifest().id(), plugin.manifest());
        return plugin;
    }

    public String installDir() {
        return installDir;
    }

    private LoadedPlugin parsePlugin(Path dir, Path manifestFile) {
        JsonNode root;
        try {
            root = JSON.readTree(Files.readString(manifestFile, StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("解析插件清单失败：" + manifestFile, e);
        }
        String apiVersion = text(root, "apiVersion");
        if (!API_VERSION.equals(apiVersion)) {
            throw new IllegalStateException("不支持的插件 apiVersion：" + apiVersion + "（" + manifestFile + "）");
        }
        String id = text(root, "id");
        if (id == null || !ID_PATTERN.matcher(id).matches()) {
            throw new IllegalStateException("非法插件 id：" + id + "（" + manifestFile + "）");
        }
        String name = text(root, "name");
        String version = text(root, "version");
        String description = text(root, "description");
        if (name == null || version == null) {
            throw new IllegalStateException("插件清单缺少 name / version：" + manifestFile);
        }
        ExtensionKind kind = parseKind(text(root, "kind"), manifestFile);
        TrustLevel trustLevel = parseTrustLevel(text(root, "trustLevel"));

        PluginRuntime runtime = null;
        JsonNode runtimeNode = root.get("runtime");
        if (runtimeNode != null && !runtimeNode.isNull()) {
            String type = text(runtimeNode, "type");
            if (!"stdio".equals(type)) {
                throw new IllegalStateException("Step 2 只支持 stdio 运行时：" + manifestFile);
            }
            List<String> command = new ArrayList<>();
            JsonNode commandNode = runtimeNode.get("command");
            if (commandNode != null && commandNode.isArray()) {
                for (JsonNode item : commandNode) {
                    command.add(item.asText());
                }
            }
            if (command.isEmpty()) {
                throw new IllegalStateException("插件 runtime.command 不能为空：" + manifestFile);
            }
            String cwd = text(runtimeNode, "cwd");
            JsonNode timeoutNode = runtimeNode.get("timeoutSeconds");
            int timeout = timeoutNode == null || timeoutNode.isNull() ? 60 : timeoutNode.asInt(60);
            runtime = new PluginRuntime(type, List.copyOf(command),
                    (cwd == null || cwd.isBlank() ? "." : cwd), timeout);
        }

        List<PluginSkill> skills = new ArrayList<>();
        JsonNode skillsNode = root.get("skills");
        if (skillsNode != null && skillsNode.isArray()) {
            for (JsonNode skillNode : skillsNode) {
                String key = text(skillNode, "key");
                String skillName = text(skillNode, "name");
                String skillDescription = text(skillNode, "description");
                String file = text(skillNode, "file");
                if (key == null || skillName == null || file == null) {
                    throw new IllegalStateException("插件技能缺少 key / name / file：" + manifestFile);
                }
                Path skillFile = dir.resolve(file).normalize();
                if (!skillFile.startsWith(dir.normalize())) {
                    throw new IllegalStateException("技能文件越出插件目录：" + file);
                }
                try {
                    String prompt = Files.readString(skillFile, StandardCharsets.UTF_8);
                    skills.add(new PluginSkill(id, key, skillName,
                            skillDescription == null ? "" : skillDescription, prompt));
                } catch (IOException e) {
                    throw new IllegalStateException("读取技能文件失败：" + skillFile, e);
                }
            }
        }

        ExtensionManifest manifest = new ExtensionManifest(
                apiVersion, id, name, version, kind,
                text(root, "contractVersion") == null ? "tools/v1" : text(root, "contractVersion"),
                description == null ? "" : description);
        return new LoadedPlugin(manifest, trustLevel, runtime, List.copyOf(skills), dir.toAbsolutePath().normalize());
    }

    private static ExtensionKind parseKind(String kind, Path manifestFile) {
        if (kind == null) {
            throw new IllegalStateException("插件清单缺少 kind：" + manifestFile);
        }
        return switch (kind) {
            case "tool-plugin" -> ExtensionKind.TOOL_PLUGIN;
            case "harness" -> ExtensionKind.HARNESS;
            case "mcp-host" -> ExtensionKind.MCP_HOST;
            case "model-provider" -> ExtensionKind.MODEL_PROVIDER;
            case "channel" -> ExtensionKind.CHANNEL;
            case "trigger" -> ExtensionKind.TRIGGER;
            case "executor" -> ExtensionKind.EXECUTOR;
            case "storage" -> ExtensionKind.STORAGE;
            case "policy" -> ExtensionKind.POLICY;
            case "identity" -> ExtensionKind.IDENTITY;
            case "telemetry" -> ExtensionKind.TELEMETRY;
            case "memory" -> ExtensionKind.MEMORY;
            case "ui" -> ExtensionKind.UI;
            case "theme" -> ExtensionKind.THEME;
            default -> throw new IllegalStateException("未知插件 kind：" + kind + "（" + manifestFile + "）");
        };
    }

    private static TrustLevel parseTrustLevel(String value) {
        if (value == null) {
            return TrustLevel.COMMUNITY;
        }
        return switch (value.toLowerCase()) {
            case "builtin" -> TrustLevel.BUILTIN;
            case "verified" -> TrustLevel.VERIFIED;
            default -> TrustLevel.COMMUNITY;
        };
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText();
        return text.isBlank() ? null : text;
    }

    public Collection<LoadedPlugin> loadedPlugins() {
        return Map.copyOf(plugins).values();
    }

    public Optional<LoadedPlugin> loadedPlugin(String extensionId) {
        return Optional.ofNullable(plugins.get(extensionId));
    }

    public boolean isBuiltin(String extensionId) {
        return !plugins.containsKey(extensionId);
    }

    public List<PluginSkill> skills() {
        List<PluginSkill> out = new ArrayList<>();
        for (LoadedPlugin plugin : loadedPlugins()) {
            out.addAll(plugin.skills());
        }
        return out;
    }

    public Optional<PluginSkill> findSkill(String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        return skills().stream().filter(skill -> skill.key().equals(key)).findFirst();
    }
}
