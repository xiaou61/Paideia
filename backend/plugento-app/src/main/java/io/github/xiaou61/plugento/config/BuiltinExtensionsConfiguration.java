package io.github.xiaou61.plugento.config;

import io.github.xiaou61.plugento.builtin.harness.DefaultHarnessEngine;
import io.github.xiaou61.plugento.builtin.llm.OpenAiCompatibleModelProvider;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionKind;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionManifest;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEngine;
import io.github.xiaou61.plugento.kernel.api.model.ModelProvider;
import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import io.github.xiaou61.plugento.kernel.extension.ExtensionManager;
import io.github.xiaou61.plugento.kernel.slot.SlotRegistry;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 装配层：把内置实现经由 SlotRegistry 注册，内核不直接引用任何 builtin 类。 */
@Configuration(proxyBeanMethods = false)
public class BuiltinExtensionsConfiguration {

    @Bean
    DefaultHarnessEngine defaultHarnessEngine() {
        return new DefaultHarnessEngine();
    }

    @Bean
    OpenAiCompatibleModelProvider openAiCompatibleModelProvider() {
        return new OpenAiCompatibleModelProvider();
    }

    @Bean
    ApplicationRunner registerBuiltinExtensions(SlotRegistry slotRegistry,
            ExtensionManager extensionManager,
            DefaultHarnessEngine harnessEngine,
            OpenAiCompatibleModelProvider modelProvider) {
        return args -> {
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-harness-default", "默认 Harness（薄循环）", "0.1.0",
                    ExtensionKind.HARNESS, "harness/v1", "纯 Java 薄循环 Harness"));
            extensionManager.register(new ExtensionManifest(
                    "plugento/v1", "builtin-llm-openai", "内置模型适配（OpenAI 兼容）", "0.1.0",
                    ExtensionKind.MODEL_PROVIDER, "model/v1", "OpenAI 兼容流式适配器"));
            slotRegistry.register(SlotType.HARNESS, "builtin-harness-default", HarnessEngine.class, harnessEngine);
            slotRegistry.register(SlotType.MODEL_PROVIDER, "builtin-llm-openai", ModelProvider.class, modelProvider);
        };
    }
}
