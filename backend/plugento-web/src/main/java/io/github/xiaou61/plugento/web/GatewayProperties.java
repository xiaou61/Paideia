package io.github.xiaou61.plugento.web;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 模型路由网关管理代理配置（前缀 plugento.gateway）；默认关闭。 */
@ConfigurationProperties(prefix = "plugento.gateway")
public record GatewayProperties(Boolean enabled, String baseUrl, String adminToken) {

    public GatewayProperties {
        enabled = Boolean.TRUE.equals(enabled);
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "http://127.0.0.1:9000" : trim(baseUrl.trim());
        adminToken = adminToken == null ? "" : adminToken.trim();
    }

    private static String trim(String value) {
        String result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
