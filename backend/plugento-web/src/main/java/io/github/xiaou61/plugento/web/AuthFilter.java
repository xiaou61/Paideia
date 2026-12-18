package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AccountApi;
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
import tools.jackson.databind.ObjectMapper;

/** /api/v1/** 的统一 Bearer 认证过滤器；公开端点只有登录、刷新、登出。 */
@Component
public class AuthFilter extends OncePerRequestFilter {

    public static final String PRINCIPAL_ATTRIBUTE = "plugento.principal";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AccountApi accountApi;

    public AuthFilter(AccountApi accountApi) {
        this.accountApi = accountApi;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/v1/") || "OPTIONS".equalsIgnoreCase(request.getMethod()) || isPublic(path)) {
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
            request.setAttribute(PRINCIPAL_ATTRIBUTE, user);
            chain.doFilter(request, response);
        } catch (UnauthenticatedException e) {
            writeUnauthorized(response, e.getMessage());
        }
    }

    private static boolean isPublic(String path) {
        return "/api/v1/auth/login".equals(path)
                || "/api/v1/auth/refresh".equals(path)
                || "/api/v1/auth/logout".equals(path);
    }

    private static void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(JSON.writeValueAsString(Map.of("error",
                message == null || message.isBlank() ? "未登录" : message)));
    }
}
