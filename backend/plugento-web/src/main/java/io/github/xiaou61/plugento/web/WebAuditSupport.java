package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.common.util.Errors;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.web.servlet.HandlerMapping;

/** 从 HTTP 请求提取审计日志所需的非敏感上下文信息（不记录请求体/密码/令牌）。 */
final class WebAuditSupport {

    private WebAuditSupport() {}

    static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String first = forwarded.split(",")[0].trim();
            if (!first.isEmpty()) {
                return truncate(first, 64);
            }
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return truncate(realIp.trim(), 64);
        }
        return truncate(request.getRemoteAddr(), 64);
    }

    static String userAgent(HttpServletRequest request) {
        String value = request.getHeader("User-Agent");
        return value == null || value.isBlank() ? null : truncate(value, 500);
    }

    static String targetId(HttpServletRequest request) {
        Object attribute = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (!(attribute instanceof Map<?, ?> variables) || variables.isEmpty()) {
            return null;
        }
        String joined = variables.values().stream()
                .filter(value -> value != null && !String.valueOf(value).isBlank())
                .map(String::valueOf)
                .reduce((a, b) -> a + "/" + b)
                .orElse(null);
        return joined == null ? null : truncate(joined, 128);
    }

    static String errorMessage(Throwable error) {
        return error == null ? null : Errors.message(error, 500);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
