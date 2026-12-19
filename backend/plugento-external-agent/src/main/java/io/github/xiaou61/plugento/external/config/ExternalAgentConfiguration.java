package io.github.xiaou61.plugento.external.config;

import io.github.xiaou61.plugento.external.sandbox.SandboxLauncher;
import io.github.xiaou61.plugento.kernel.api.module.ModuleDescriptor;
import io.github.xiaou61.plugento.kernel.api.module.PlatformModule;
import java.util.List;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 外部 Agent 可选模块装配：只有 plugento.external-agents.enabled=true 时才注册 Bean 与 Mapper。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "plugento.external-agents", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ExternalAgentProperties.class)
@MapperScan("io.github.xiaou61.plugento.external.persistence")
public class ExternalAgentConfiguration {

    @Bean
    SandboxLauncher externalAgentSandboxLauncher(ExternalAgentProperties properties) {
        return new SandboxLauncher(properties);
    }

    @Bean
    PlatformModule externalAgentPlatformModule() {
        return () -> new ModuleDescriptor("external-agents", "外部 Agent",
                "外部 Agent 运行底座（Docker 云端沙箱：Codex / Claude Code / Pi）",
                List.of("external-agents"), List.of("external"), List.of());
    }
}
