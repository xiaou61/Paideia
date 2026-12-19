package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.kernel.api.module.ModuleDescriptor;
import io.github.xiaou61.plugento.kernel.api.module.PlatformModule;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 模型路由网关管理代理装配：只有 plugento.gateway.enabled=true 时注册能力与代理。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "plugento.gateway", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(GatewayProperties.class)
public class GatewayConfiguration {

    @Bean
    PlatformModule modelGatewayPlatformModule() {
        return () -> new ModuleDescriptor("model-gateway", "模型路由网关",
                "模型路由网关（Go 数据面：多 Provider / Key、回退与实时流转图）",
                List.of("model-gateway"), List.of("gateway"), List.of());
    }
}
