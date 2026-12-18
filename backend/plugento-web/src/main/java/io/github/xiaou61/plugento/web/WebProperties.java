package io.github.xiaou61.plugento.web;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Web 层配置（前缀 plugento.web）。 */
@ConfigurationProperties(prefix = "plugento.web")
public record WebProperties(List<String> allowedOrigins) {

    public WebProperties {
        allowedOrigins = allowedOrigins == null || allowedOrigins.isEmpty()
                ? List.of("http://localhost:5173")
                : List.copyOf(allowedOrigins);
    }
}
