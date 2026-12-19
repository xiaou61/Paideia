package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.common.util.Errors;
import io.github.xiaou61.plugento.common.util.Json;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.ContentCachingRequestWrapper;

/** 从 HTTP 请求提取审计日志所需的非敏感上下文信息（敏感字段一律脱敏，不记录密码/令牌/密钥）。 */
final class WebAuditSupport {

    static final String TARGET_ID_ATTRIBUTE = "plugento.audit.targetId";

    private static final int MAX_STRING_LENGTH = 400;
    private static final int MAX_JSON_LENGTH = 4000;
    private static final int MAX_LIST_ITEMS = 50;
    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "newpassword", "oldpassword", "passwd", "token", "refreshtoken",
            "accesstoken", "apikey", "api_key", "secret", "clientsecret", "secretkey",
            "authorization", "credential", "credentials", "privatekey", "cookie");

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
        Object override = request.getAttribute(TARGET_ID_ATTRIBUTE);
        if (override != null && !String.valueOf(override).isBlank()) {
            return truncate(String.valueOf(override), 128);
        }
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

    /** 提取脱敏后的请求参数：路径变量 + 查询参数 + JSON 请求体。 */
    static String requestJson(HttpServletRequest request) {
        Map<String, Object> summary = new LinkedHashMap<>();
        Object pathAttr = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (pathAttr instanceof Map<?, ?> pathVars && !pathVars.isEmpty()) {
            summary.put("path", sanitize(pathVars));
        }
        Map<String, String[]> params = request.getParameterMap();
        if (params != null && !params.isEmpty()) {
            Map<String, Object> query = new LinkedHashMap<>();
            params.forEach((key, values) -> {
                if (isSensitiveKey(key)) {
                    query.put(key, "******");
                } else if (values == null || values.length == 0) {
                    query.put(key, null);
                } else if (values.length == 1) {
                    query.put(key, sanitizeValue(values[0]));
                } else {
                    List<Object> list = new ArrayList<>();
                    for (String value : values) {
                        list.add(sanitizeValue(value));
                    }
                    query.put(key, list);
                }
            });
            summary.put("query", query);
        }
        if (request instanceof ContentCachingRequestWrapper wrapper) {
            byte[] body = wrapper.getContentAsByteArray();
            String contentType = request.getContentType();
            if (body.length > 0 && contentType != null
                    && contentType.toLowerCase(Locale.ROOT).startsWith("application/json")) {
                try {
                    Object parsed = Json.mapper().readValue(body, Object.class);
                    summary.put("body", sanitize(parsed));
                } catch (Exception e) {
                    summary.put("body", "<无法解析的 JSON>");
                }
            }
        }
        if (summary.isEmpty()) {
            return null;
        }
        return truncateJson(summary);
    }

    /** 将服务层记录的 before/after 差异脱敏并截断为 JSON 文本。 */
    static String changesJson(Map<String, ?> changes) {
        if (changes == null || changes.isEmpty()) {
            return null;
        }
        return truncateJson(changes);
    }

    private static String truncateJson(Object value) {
        String json = Json.stringify(sanitize(value));
        if (json.length() <= MAX_JSON_LENGTH) {
            return json;
        }
        return Json.stringify(Map.of(
                "truncated", true,
                "preview", json.substring(0, MAX_JSON_LENGTH - 100)));
    }

    private static Object sanitize(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> out = new LinkedHashMap<>();
            map.forEach((key, item) -> {
                String name = String.valueOf(key);
                out.put(name, isSensitiveKey(name) ? "******" : sanitize(item));
            });
            return out;
        }
        if (value instanceof Iterable<?> iterable) {
            List<Object> out = new ArrayList<>();
            int count = 0;
            for (Object item : iterable) {
                if (count >= MAX_LIST_ITEMS) {
                    out.add("…（已截断）");
                    break;
                }
                out.add(sanitize(item));
                count++;
            }
            return out;
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value;
        }
        return sanitizeValue(String.valueOf(value));
    }

    private static Object sanitizeValue(String value) {
        if (value == null) {
            return null;
        }
        return truncate(value, MAX_STRING_LENGTH);
    }

    private static boolean isSensitiveKey(String key) {
        if (key == null) {
            return false;
        }
        String normalized = key.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
        if (SENSITIVE_KEYS.contains(normalized)) {
            return true;
        }
        return normalized.contains("password")
                || normalized.contains("token")
                || normalized.contains("secret")
                || normalized.contains("apikey")
                || normalized.contains("privatekey");
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
