package io.github.xiaou61.plugento.account.internal;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 认证配置（前缀 plugento.auth）；secret 必须显式配置且不少于 32 字符。 */
@ConfigurationProperties(prefix = "plugento.auth")
public record AuthProperties(String secret, String issuer, Duration tokenTtl, Duration refreshTtl) {

    private static final Duration DEFAULT_TOKEN_TTL = Duration.ofMinutes(15);
    private static final Duration DEFAULT_REFRESH_TTL = Duration.ofDays(14);
    private static final int MIN_SECRET_LENGTH = 32;

    public AuthProperties {
        if (secret == null || secret.length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException("plugento.auth.secret 必须配置且不少于 " + MIN_SECRET_LENGTH + " 字符");
        }
        issuer = issuer == null || issuer.isBlank() ? "plugento" : issuer;
        tokenTtl = tokenTtl == null || tokenTtl.isZero() || tokenTtl.isNegative() ? DEFAULT_TOKEN_TTL : tokenTtl;
        refreshTtl = refreshTtl == null || refreshTtl.isZero() || refreshTtl.isNegative() ? DEFAULT_REFRESH_TTL : refreshTtl;
    }
}
