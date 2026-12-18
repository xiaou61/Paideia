package io.github.xiaou61.plugento.config;

import io.github.xiaou61.plugento.builtin.files.LocalFileStorage;
import io.github.xiaou61.plugento.builtin.harness.DefaultHarnessEngine;
import io.github.xiaou61.plugento.builtin.harness.acp.AcpHarnessEngine;
import io.github.xiaou61.plugento.builtin.llm.OpenAiCompatibleModelProvider;
import io.github.xiaou61.plugento.builtin.mcp.McpToolProvider;
import io.github.xiaou61.plugento.builtin.mcp.StdioMcpHost;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionKind;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionManifest;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEngine;
import io.github.xiaou61.plugento.kernel.api.mcp.McpHost;
import io.github.xiaou61.plugento.kernel.api.mcp.McpServerSpec;
import io.github.xiaou61.plugento.kernel.api.model.ModelProvider;
import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import io.github.xiaou61.plugento.kernel.api.storage.FileStorage;
import io.github.xiaou61.plugento.kernel.extension.ExtensionManager;
import io.github.xiaou61.plugento.kernel.slot.SlotRegistry;
import io.github.xiaou61.plugento.kernel.tool.ToolRegistry;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 装配层：把内置实现与本地插件经由 SlotRegistry / ToolRegistry 注册，内核不直接引用任何 builtin 类。 */
@Configuration(proxyBeanMethods = false)
public class BuiltinExtensionsConfiguration {

    private static final Logger log = LoggerFactory.getLogger(BuiltinExtensionsConfiguration.class);

    @Bean
    DefaultHarnessEngine defaultHarnessEngine() {
        return new DefaultHarnessEngine();
    }

    @Bean
    OpenAiCompatibleModelProvider openAiCompatibleModelProvider() {
        return new OpenAiCompatibleModelProvider();
    }

    @Bean
    LocalFileStorage localFileStorage(@Value("${plugento.files.dir:data/files}") String filesDir) {
        return new LocalFileStorage(filesDir);
    }

    @Bean
    StdioMcpHost stdioMcpHost() {
        return new StdioMcpHost();
    }

    @Bean
    ApplicationRunner registerBuiltinExtensions(SlotRegistry slotRegistry,
            ExtensionManager extensionManager,
            ToolRegistry toolRegistry,
            DefaultHarnessEngine harnessEngine,
            OpenAiCompatibleModelProvider modelProvider,
            LocalFileStorage fileStorage,
            StdioMcpHost mcpHost,
            @Value("${plugento.files.artifacts-dir:data/artifacts}") String artifactsDir,
            @Value("${plugento.acp.command:}") String acpCommand) {
        return args -> {
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-harness-default", "默认 Harness（薄循环）", "0.1.0",
                    ExtensionKind.HARNESS, "harness/v1", "纯 Java 薄循环 Harness"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-llm-openai", "内置模型适配（OpenAI 兼容）", "0.1.0",
                    ExtensionKind.MODEL_PROVIDER, "model/v1", "OpenAI 兼容流式适配器"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-files-local", "本地文件存储", "0.1.0",
                    ExtensionKind.STORAGE, "storage/v1", "本地目录 FileStorage"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-mcp", "内置 MCP Host（官方 Java SDK）", "0.1.0",
                    ExtensionKind.MCP_HOST, "mcp-host/v1", "stdio 子进程托管 MCP Host"));
            slotRegistry.register(SlotType.HARNESS, "builtin-harness-default", HarnessEngine.class, harnessEngine);
            slotRegistry.register(SlotType.MODEL_PROVIDER, "builtin-llm-openai", ModelProvider.class, modelProvider);
            slotRegistry.register(SlotType.FILE_STORAGE, "builtin-files-local", FileStorage.class, fileStorage);
            slotRegistry.register(SlotType.MCP_HOST, "builtin-mcp", McpHost.class, mcpHost);
            if (acpCommand != null && !acpCommand.isBlank()) {
                List<String> command = List.of(acpCommand.trim().split("\\s+"));
                extensionManager.register(new ExtensionManifest(
                        "plugento/v1", "harness-acp", "ACP 外部 Harness 适配", "0.1.0",
                        ExtensionKind.HARNESS, "harness/v1", "通过 ACP v1 接入外部 agent 进程"));
                slotRegistry.offer(SlotType.HARNESS, "harness-acp", HarnessEngine.class,
                        new AcpHarnessEngine(command, Path.of(System.getProperty("user.dir")).toAbsolutePath()));
                log.info("已登记 ACP 外部 Harness：{}", acpCommand);
            }

            String artifactRoot = Path.of(artifactsDir).toAbsolutePath().normalize().toString();
            List<ExtensionManager.LoadedPlugin> plugins = extensionManager.loadPlugins();
            for (ExtensionManager.LoadedPlugin plugin : plugins) {
                if (plugin.manifest().kind() != ExtensionKind.TOOL_PLUGIN || plugin.runtime() == null) {
                    continue;
                }
                ExtensionManager.PluginRuntime runtime = plugin.runtime();
                String command = runtime.command().get(0);
                List<String> argsList = runtime.command().size() > 1
                        ? runtime.command().subList(1, runtime.command().size())
                        : List.of();
                String cwd = plugin.directory().resolve(runtime.cwd()).normalize().toString();
                Map<String, String> env = new LinkedHashMap<>();
                env.put("PLUGENTO_ARTIFACT_DIR", artifactRoot);
                McpServerSpec spec = new McpServerSpec(
                        plugin.manifest().id(), command, argsList, cwd, env, runtime.timeoutSeconds());
                toolRegistry.register(plugin.manifest().id(), plugin.trustLevel(),
                        new McpToolProvider(mcpHost, spec, plugin.manifest().id()));
                log.info("已加载工具插件：{}（{} 个技能，trust={}）",
                        plugin.manifest().id(), plugin.skills().size(), plugin.trustLevel());
            }
        };
    }
}
