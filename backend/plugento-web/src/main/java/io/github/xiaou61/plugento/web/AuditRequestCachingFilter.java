package io.github.xiaou61.plugento.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

/** 仅缓存 JSON 请求体，供审计拦截器在请求结束后读取脱敏参数；不缓存上传文件流。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuditRequestCachingFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String contentType = request.getContentType();
        if (contentType != null
                && contentType.toLowerCase(Locale.ROOT).startsWith("application/json")
                && !(request instanceof ContentCachingRequestWrapper)) {
            chain.doFilter(new ContentCachingRequestWrapper(request, 64 * 1024), response);
            return;
        }
        chain.doFilter(request, response);
    }
}
