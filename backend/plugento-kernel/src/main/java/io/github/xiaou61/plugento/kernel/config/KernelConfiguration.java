package io.github.xiaou61.plugento.kernel.config;

import org.mybatis.spring.annotation.MapperScan;
import org.mybatis.spring.boot.autoconfigure.ConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 内核模块的持久化装配与 MyBatis 全局约定。 */
@Configuration(proxyBeanMethods = false)
@MapperScan("io.github.xiaou61.plugento.kernel.persistence")
public class KernelConfiguration {

    @Bean
    ConfigurationCustomizer plugentoMyBatisCustomizer() {
        return configuration -> configuration.setMapUnderscoreToCamelCase(true);
    }
}
