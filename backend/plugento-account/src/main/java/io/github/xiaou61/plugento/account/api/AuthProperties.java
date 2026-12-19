package io.github.xiaou61.plugento.account.api;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 认证配置（前缀 plugento.auth）：服务端不透明会话 + HttpOnly Cookie。 */
@ConfigurationProperties(prefix = "plugento.auth")
public record AuthProperties(Boolean cookieSecure, String cookieName, Duration sessionIdleTtl, Duration sessionMaxTtl) {

    private static final Duration DEFAULT_IDLE_TTL = Duration.ofHours(12);
    private static final Duration DEFAULT_MAX_TTL = Duration.ofDays(7);

    public AuthProperties {
        cookieSecure = Boolean.TRUE.equals(cookieSecure);
        cookieName = cookieName == null || cookieName.isBlank() ? "plugento_session" : cookieName.trim();
        sessionIdleTtl = sessionIdleTtl == null || sessionIdleTtl.isZero() || sessionIdleTtl.isNegative()
                ? DEFAULT_IDLE_TTL : sessionIdleTtl;
        sessionMaxTtl = sessionMaxTtl == null || sessionMaxTtl.isZero() || sessionMaxTtl.isNegative()
                ? DEFAULT_MAX_TTL : sessionMaxTtl;
        if (sessionMaxTtl.compareTo(sessionIdleTtl) < 0) {
            sessionMaxTtl = sessionIdleTtl;
        }
    }
}
