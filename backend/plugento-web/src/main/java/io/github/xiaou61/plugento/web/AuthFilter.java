package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AccountApi;
import io.github.xiaou61.plugento.account.api.AuthProperties;
import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.account.api.UnauthenticatedException;
import io.github.xiaou61.plugento.common.util.Json;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** /api/v1/** 的统一 Cookie 会话认证过滤器 + 同源/CSRF 校验；公开端点只有登录、登出与 Agent 图标。 */
@Component
public class AuthFilter extends OncePerRequestFilter {

    public static final String PRINCIPAL_ATTRIBUTE = "plugento.principal";

    private final AccountApi accountApi;
    private final AuthProperties authProperties;
    private final WebProperties webProperties;

    public AuthFilter(AccountApi accountApi, AuthProperties authProperties, WebProperties webProperties) {
        this.accountApi = accountApi;
        this.authProperties = authProperties;
        this.webProperties = webProperties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/v1/") || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        if (!isSafeMethod(request.getMethod()) && !isSameOrigin(request)) {
            writeError(response, HttpServletResponse.SC_FORBIDDEN, "跨站请求被拒绝");
            return;
        }
        if (isPublic(request.getMethod(), path)) {
            chain.doFilter(request, response);
            return;
        }
        String token = readSessionToken(request);
        if (token == null) {
            writeUnauthorized(response, "未登录");
            return;
        }
        try {
            AuthenticatedUser user = accountApi.authenticate(token);
            if (isAdminPath(path) && !"ADMIN".equals(user.role())) {
                writeError(response, HttpServletResponse.SC_FORBIDDEN, "需要管理员权限");
                return;
            }
            request.setAttribute(PRINCIPAL_ATTRIBUTE, user);
            chain.doFilter(request, response);
        } catch (UnauthenticatedException e) {
            writeUnauthorized(response, e.getMessage());
        }
    }

    private String readSessionToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (authProperties.cookieName().equals(cookie.getName()) && cookie.getValue() != null
                        && !cookie.getValue().isBlank()) {
                    return cookie.getValue();
                }
            }
        }
        // 可选：允许非浏览器客户端使用同一不透明会话令牌作为 Bearer（不是 JWT）
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String bearer = header.substring(7).trim();
            if (!bearer.isBlank()) {
                return bearer;
            }
        }
        return null;
    }

    private static boolean isSafeMethod(String method) {
        return "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method) || "OPTIONS".equalsIgnoreCase(method);
    }

    private boolean isSameOrigin(HttpServletRequest request) {
        String site = trim(request.getHeader("Sec-Fetch-Site"));
        if (!site.isEmpty() && !"same-origin".equalsIgnoreCase(site) && !"none".equalsIgnoreCase(site)) {
            return false;
        }
        String origin = trim(request.getHeader("Origin"));
        if (!origin.isEmpty()) {
            return matchesHost(request, origin) || originAllowed(origin);
        }
        String referer = trim(request.getHeader("Referer"));
        if (!referer.isEmpty()) {
            return matchesHost(request, referer) || originAllowed(referer);
        }
        return true;
    }

    private boolean originAllowed(String value) {
        for (String allowed : webProperties.allowedOrigins()) {
            if (allowed == null) {
                continue;
            }
            String normalized = allowed.trim();
            while (normalized.endsWith("/")) {
                normalized = normalized.substring(0, normalized.length() - 1);
            }
            if (value.equalsIgnoreCase(normalized) || value.startsWith(normalized + "/")) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesHost(HttpServletRequest request, String value) {
        try {
            URI uri = URI.create(value);
            String authority = uri.getAuthority();
            if (authority == null || authority.contains("@") || uri.getHost() == null) {
                return false;
            }
            String host = trim(request.getHeader("X-Forwarded-Host"));
            if (host.isEmpty()) {
                host = trim(request.getHeader("Host"));
            }
            return !host.isEmpty() && host.equalsIgnoreCase(authority);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static boolean isPublic(String method, String path) {
        return "/api/v1/auth/login".equals(path)
                || "/api/v1/auth/logout".equals(path)
                || ("GET".equalsIgnoreCase(method) && path.startsWith("/api/v1/agent-icons/"));
    }

    private static boolean isAdminPath(String path) {
        return path.startsWith("/api/v1/extensions")
                || path.startsWith("/api/v1/slots")
                || path.startsWith("/api/v1/llm-profiles")
                || path.startsWith("/api/v1/agent-profiles")
                || path.startsWith("/api/v1/members")
                || path.startsWith("/api/v1/admin/");
    }

    private static void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        writeError(response, HttpServletResponse.SC_UNAUTHORIZED, message == null || message.isBlank() ? "未登录" : message);
    }

    private static void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(Json.stringify(Map.of("error", message)));
    }
}
