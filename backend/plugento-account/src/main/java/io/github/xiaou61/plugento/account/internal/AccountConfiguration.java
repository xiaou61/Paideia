package io.github.xiaou61.plugento.account.internal;

import org.mybatis.spring.annotation.MapperScan;
import io.github.xiaou61.plugento.account.api.AuthProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AuthProperties.class)
@MapperScan("io.github.xiaou61.plugento.account.internal.persistence")
public class AccountConfiguration {}
