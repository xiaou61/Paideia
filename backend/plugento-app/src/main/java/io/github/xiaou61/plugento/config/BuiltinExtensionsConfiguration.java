package io.github.xiaou61.plugento.config;

import io.github.xiaou61.plugento.builtin.files.LocalFileStorage;
import io.github.xiaou61.plugento.builtin.harness.DefaultHarnessEngine;
import io.github.xiaou61.plugento.builtin.harness.acp.AcpHarnessEngine;
import io.github.xiaou61.plugento.builtin.llm.OpenAiCompatibleModelProvider;
import io.github.xiaou61.plugento.builtin.mcp.McpToolProvider;
import io.github.xiaou61.plugento.builtin.mcp.StdioMcpHost;
import io.github.xiaou61.plugento.kernel.api.channel.ChannelAdapter;
import io.github.xiaou61.plugento.kernel.api.context.ContextProvider;
import io.github.xiaou61.plugento.kernel.api.executor.RunExecutor;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionConfigProvider;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionKind;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionSource;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionManifest;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEngine;
import io.github.xiaou61.plugento.kernel.api.identity.IdentityProvider;
import io.github.xiaou61.plugento.kernel.api.mcp.McpHost;
import io.github.xiaou61.plugento.kernel.api.mcp.McpServerSpec;
import io.github.xiaou61.plugento.kernel.api.model.ModelProvider;
import io.github.xiaou61.plugento.kernel.api.policy.PolicyProvider;
import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import io.github.xiaou61.plugento.kernel.api.telemetry.TelemetryExporter;
import io.github.xiaou61.plugento.kernel.api.tool.ToolProvider;
import io.github.xiaou61.plugento.kernel.api.trigger.TriggerProvider;
import io.github.xiaou61.plugento.kernel.api.ui.UiHost;
import io.github.xiaou61.plugento.kernel.api.storage.FileStorage;
import io.github.xiaou61.plugento.kernel.extension.ExtensionManager;
import io.github.xiaou61.plugento.kernel.executor.PlatformThreadRunExecutor;
import io.github.xiaou61.plugento.kernel.executor.VirtualThreadRunExecutor;
import io.github.xiaou61.plugento.kernel.policy.StrictConfirmPolicyProvider;
import io.github.xiaou61.plugento.kernel.policy.TrustAwarePolicyProvider;
import io.github.xiaou61.plugento.kernel.slot.SlotRegistry;
import io.github.xiaou61.plugento.kernel.tool.AggregateToolProvider;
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
    StrictConfirmPolicyProvider strictConfirmPolicyProvider() {
        return new StrictConfirmPolicyProvider();
    }

    @Bean
    PlatformThreadRunExecutor platformThreadRunExecutor() {
        return new PlatformThreadRunExecutor();
    }

    @Bean
    ApplicationRunner registerBuiltinExtensions(SlotRegistry slotRegistry,
            ExtensionManager extensionManager,
            ToolRegistry toolRegistry,
            DefaultHarnessEngine harnessEngine,
            OpenAiCompatibleModelProvider modelProvider,
            LocalFileStorage fileStorage,
            StdioMcpHost mcpHost,
            AggregateToolProvider aggregateToolProvider,
            ContextProvider contextProvider,
            ChannelAdapter channelAdapter,
            TriggerProvider triggerProvider,
            VirtualThreadRunExecutor virtualThreadRunExecutor,
            PlatformThreadRunExecutor platformThreadRunExecutor,
            TrustAwarePolicyProvider trustAwarePolicyProvider,
            StrictConfirmPolicyProvider strictConfirmPolicyProvider,
            IdentityProvider identityProvider,
            ExtensionSource extensionSource,
            TelemetryExporter telemetryExporter,
            UiHost uiHost,
            ExtensionConfigProvider extensionConfigProvider,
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
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-tool-provider-registry", "MCP 工具提供者", "0.1.0",
                    ExtensionKind.TOOL_PLUGIN, "tools/v1", "汇总 ToolRegistry 中所有插件的工具提供者"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-context-default", "默认上下文编排", "0.1.0",
                    ExtensionKind.CONTEXT, "context/v1", "基础系统提示词、技能提示与附件路径拼装"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-channel-web", "Web 渠道适配", "0.1.0",
                    ExtensionKind.CHANNEL, "channel/v1", "工作台 Web / SSE 渠道投递适配"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-trigger-manual", "手工触发", "0.1.0",
                    ExtensionKind.TRIGGER, "trigger/v1", "用户在会话中手动发起 Run"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-executor-virtual", "虚拟线程执行器", "0.1.0",
                    ExtensionKind.EXECUTOR, "executor/v1", "每个 Run 使用独立虚拟线程执行"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-policy-trust", "可信等级确认策略", "0.1.0",
                    ExtensionKind.POLICY, "policy/v1", "仅 builtin/verified 只读工具自动执行，其余需确认"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-policy-strict", "严格确认策略", "0.1.0",
                    ExtensionKind.POLICY, "policy/v1", "所有工具调用前都需要人工确认，适合高审慎场景"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-executor-platform", "平台线程池执行器", "0.1.0",
                    ExtensionKind.EXECUTOR, "executor/v1", "固定 8 个平台线程的线程池执行器，作为虚拟线程执行器的替代"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-identity-local", "本地身份认证", "0.1.0",
                    ExtensionKind.IDENTITY, "identity/v1", "本地账号体系 access JWT 校验"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-source-local", "本地扩展来源", "0.1.0",
                    ExtensionKind.EXTENSION_SOURCE, "extension-source/v1", "扫描本地 plugins 与安装目录"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-telemetry-logging", "日志遥测导出", "0.1.0",
                    ExtensionKind.TELEMETRY, "telemetry/v1", "结构化日志 + 内存事件计数"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-ui-host", "内置插件 UI 宿主", "0.1.0",
                    ExtensionKind.UI, "plugin-ui/v1", "iframe + postMessage 插件 UI 宿主能力"));
            slotRegistry.register(SlotType.HARNESS, "builtin-harness-default", HarnessEngine.class, harnessEngine);
            slotRegistry.register(SlotType.MODEL_PROVIDER, "builtin-llm-openai", ModelProvider.class, modelProvider);
            slotRegistry.register(SlotType.FILE_STORAGE, "builtin-files-local", FileStorage.class, fileStorage);
            slotRegistry.register(SlotType.MCP_HOST, "builtin-mcp", McpHost.class, mcpHost);
            slotRegistry.register(SlotType.TOOL_PROVIDER, "builtin-tool-provider-registry", ToolProvider.class, aggregateToolProvider);
            slotRegistry.register(SlotType.CONTEXT, "builtin-context-default", ContextProvider.class, contextProvider);
            slotRegistry.register(SlotType.CHANNEL, "builtin-channel-web", ChannelAdapter.class, channelAdapter);
            slotRegistry.register(SlotType.TRIGGER, "builtin-trigger-manual", TriggerProvider.class, triggerProvider);
            slotRegistry.register(SlotType.EXECUTOR, "builtin-executor-virtual", RunExecutor.class, virtualThreadRunExecutor);
            slotRegistry.offer(SlotType.EXECUTOR, "builtin-executor-platform", RunExecutor.class, platformThreadRunExecutor);
            slotRegistry.register(SlotType.POLICY, "builtin-policy-trust", PolicyProvider.class, trustAwarePolicyProvider);
            slotRegistry.offer(SlotType.POLICY, "builtin-policy-strict", PolicyProvider.class, strictConfirmPolicyProvider);
            slotRegistry.register(SlotType.IDENTITY, "builtin-identity-local", IdentityProvider.class, identityProvider);
            slotRegistry.register(SlotType.EXTENSION_SOURCE, "builtin-source-local", ExtensionSource.class, extensionSource);
            slotRegistry.register(SlotType.TELEMETRY, "builtin-telemetry-logging", TelemetryExporter.class, telemetryExporter);
            slotRegistry.register(SlotType.UI, "builtin-ui-host", UiHost.class, uiHost);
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
                        new McpToolProvider(mcpHost, spec, plugin.manifest().id(), extensionConfigProvider));
                log.info("已加载工具插件：{}（{} 个技能，trust={}）",
                        plugin.manifest().id(), plugin.skills().size(), plugin.trustLevel());
            }
        };
    }
}
