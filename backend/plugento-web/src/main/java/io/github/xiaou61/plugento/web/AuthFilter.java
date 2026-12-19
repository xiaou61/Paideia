package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AccountApi;
import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.account.api.UnauthenticatedException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** /api/v1/** 的统一 Bearer 认证过滤器；公开端点只有登录、刷新、登出。 */
@Component
public class AuthFilter extends OncePerRequestFilter {

    public static final String PRINCIPAL_ATTRIBUTE = "plugento.principal";

    private final AccountApi accountApi;

    public AuthFilter(AccountApi accountApi) {
        this.accountApi = accountApi;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/v1/") || "OPTIONS".equalsIgnoreCase(request.getMethod())
                || isPublic(request.getMethod(), path)) {
            chain.doFilter(request, response);
            return;
        }
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            writeUnauthorized(response, "未登录");
            return;
        }
        try {
            AuthenticatedUser user = accountApi.authenticate(header.substring(7).trim());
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

    private static boolean isPublic(String method, String path) {
        return "/api/v1/auth/login".equals(path)
                || "/api/v1/auth/refresh".equals(path)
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
