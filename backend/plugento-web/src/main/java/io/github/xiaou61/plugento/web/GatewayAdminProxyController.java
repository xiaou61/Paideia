package io.github.xiaou61.plugento.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * 模型路由网关管理代理：浏览器携带 Plugento 管理端 JWT 访问 {@code /api/v1/admin/gateway/**}，
 * 由后端校验管理员权限并注入内部 {@code PLUGENTO_GATEWAY_ADMIN_TOKEN} 后转发到内网 Go 网关
 * {@code /admin/api/**}；SSE 流式透传。浏览器不接触网关管理 Token，也不需要二次登录。
 */
@RestController
@RequestMapping("/api/v1/admin/gateway")
@ConditionalOnProperty(prefix = "plugento.gateway", name = "enabled", havingValue = "true")
public class GatewayAdminProxyController {

    private static final Logger log = LoggerFactory.getLogger(GatewayAdminProxyController.class);
    private static final String PREFIX = "/api/v1/admin/gateway";
    private static final int MAX_BODY_BYTES = 2 * 1024 * 1024;

    private final GatewayProperties properties;
    private final HttpClient http;

    public GatewayAdminProxyController(GatewayProperties properties) {
        this.properties = properties;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @RequestMapping(value = "/**", method = RequestMethod.GET)
    public void proxyGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String rest = restPath(request);
        if (!allowedPath(rest)) {
            writeError(response, HttpServletResponse.SC_NOT_FOUND, "接口不存在");
            return;
        }
        if ("stream".equals(rest)) {
            proxyStream(request, response, rest);
            return;
        }
        proxyJson(request, response, rest);
    }

    @AuditAction(action = "gateway.config", description = "修改模型路由网关配置", targetType = "gateway")
    @RequestMapping(value = "/**", method = {RequestMethod.POST, RequestMethod.PATCH, RequestMethod.DELETE})
    public void proxyWrite(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String rest = restPath(request);
        if (!allowedPath(rest)) {
            writeError(response, HttpServletResponse.SC_NOT_FOUND, "接口不存在");
            return;
        }
        proxyJson(request, response, rest);
    }

    private void proxyJson(HttpServletRequest request, HttpServletResponse response, String rest) throws IOException {
        byte[] body = readBody(request);
        if (body == null) {
            writeError(response, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "请求体过大");
            return;
        }
        HttpRequest.Builder builder = HttpRequest.newBuilder(targetUri(request, rest))
                .timeout(Duration.ofSeconds(60));
        String contentType = request.getContentType();
        builder.header("Content-Type", contentType == null || contentType.isBlank()
                ? "application/json" : contentType);
        String accept = request.getHeader("Accept");
        builder.header("Accept", accept == null || accept.isBlank() ? "application/json" : accept);
        if (!properties.adminToken().isBlank()) {
            builder.header("Authorization", "Bearer " + properties.adminToken());
        }
        HttpRequest.BodyPublisher publisher = body.length == 0
                ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body);
        builder.method(request.getMethod(), publisher);
        try {
            HttpResponse<byte[]> upstream = http.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
            response.setStatus(upstream.statusCode());
            response.setContentType(upstream.headers().firstValue("Content-Type")
                    .orElse("application/json; charset=utf-8"));
            upstream.headers().firstValue("Cache-Control")
                    .ifPresent(value -> response.setHeader("Cache-Control", value));
            byte[] responseBody = upstream.body();
            if (responseBody != null && responseBody.length > 0) {
                response.getOutputStream().write(responseBody);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            writeError(response, HttpServletResponse.SC_BAD_GATEWAY, "模型路由网关请求被中断");
        } catch (IOException | RuntimeException e) {
            log.warn("gateway admin proxy failed: {}", e.toString());
            writeError(response, HttpServletResponse.SC_BAD_GATEWAY, "模型路由网关暂不可用");
        }
    }

    private void proxyStream(HttpServletRequest request, HttpServletResponse response, String rest) throws IOException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(targetUri(request, rest))
                .header("Accept", "text/event-stream")
                .header("Cache-Control", "no-cache")
                .GET();
        if (!properties.adminToken().isBlank()) {
            builder.header("Authorization", "Bearer " + properties.adminToken());
        }
        String lastEventId = request.getHeader("Last-Event-ID");
        if (lastEventId != null && !lastEventId.isBlank()) {
            builder.header("Last-Event-ID", lastEventId);
        }
        try {
            HttpResponse<InputStream> upstream = http.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            response.setStatus(upstream.statusCode());
            response.setContentType(upstream.headers().firstValue("Content-Type")
                    .orElse("text/event-stream; charset=utf-8"));
            response.setHeader("Cache-Control", "no-cache");
            response.setHeader("X-Accel-Buffering", "no");
            // 立即把 SSE 响应头刷给浏览器，后续事件到达再逐块写出
            response.flushBuffer();
            try (InputStream in = upstream.body()) {
                OutputStream out = response.getOutputStream();
                byte[] buffer = new byte[4096];
                int read;
                while ((read = in.read(buffer)) >= 0) {
                    if (read > 0) {
                        out.write(buffer, 0, read);
                        out.flush();
                        response.flushBuffer();
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            writeError(response, HttpServletResponse.SC_BAD_GATEWAY, "模型路由网关请求被中断");
        } catch (IOException | RuntimeException e) {
            if (!response.isCommitted()) {
                log.warn("gateway admin stream failed: {}", e.toString());
                writeError(response, HttpServletResponse.SC_BAD_GATEWAY, "模型路由网关暂不可用");
            }
        }
    }

    private byte[] readBody(HttpServletRequest request) throws IOException {
        byte[] raw = request.getInputStream().readAllBytes();
        return raw.length > MAX_BODY_BYTES ? null : raw;
    }

    private String restPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath() == null ? "" : request.getContextPath();
        String fullPrefix = context + PREFIX;
        String rest = uri.startsWith(fullPrefix) ? uri.substring(fullPrefix.length()) : "";
        while (rest.startsWith("/")) {
            rest = rest.substring(1);
        }
        while (rest.endsWith("/")) {
            rest = rest.substring(0, rest.length() - 1);
        }
        return rest;
    }

    private static boolean allowedPath(String rest) {
        if (rest.contains("..")) {
            return false;
        }
        return rest.equals("overview") || rest.equals("stream")
                || rest.equals("providers") || rest.startsWith("providers/")
                || rest.startsWith("keys/")
                || rest.equals("models") || rest.startsWith("models/")
                || rest.equals("client-keys") || rest.startsWith("client-keys/")
                || rest.equals("requests") || rest.startsWith("requests/");
    }

    private URI targetUri(HttpServletRequest request, String rest) {
        String query = request.getQueryString();
        String suffix = query == null || query.isBlank() ? "" : "?" + query;
        return URI.create(properties.baseUrl() + "/admin/api/" + rest + suffix);
    }

    private static void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json; charset=utf-8");
        String body = "{\"error\":\"" + message.replace("\"", "\\\"") + "\"}";
        response.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
    }
}
