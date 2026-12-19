package io.github.xiaou61.plugento;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "plugento.auth.session-idle-ttl=1s",
        "plugento.auth.session-max-ttl=30s"
})
@ActiveProfiles("test")
class SessionAuthIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Test
    @DisplayName("服务端会话：HttpOnly Cookie、滑动空闲超时后拒绝并吊销会话")
    void sessionIdleTimeoutRevokesSession() throws Exception {
        HttpRequest login = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/login"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(
                        Map.of("username", "admin", "password", "plugento-dev"))))
                .build();
        HttpResponse<String> loginResp = http.send(login, HttpResponse.BodyHandlers.ofString());
        assertThat(loginResp.statusCode()).isEqualTo(200);
        String setCookie = loginResp.headers().firstValue("Set-Cookie").orElseThrow();
        assertThat(setCookie).contains("plugento_session=").contains("HttpOnly").contains("SameSite=Lax");
        String cookie = setCookie.split(";", 2)[0];
        String tokenHash = jdbcTemplate.queryForObject(
                "SELECT token_hash FROM auth_sessions ORDER BY id DESC LIMIT 1", String.class);
        assertThat(tokenHash).hasSize(64).isNotEqualTo(cookie.substring(cookie.indexOf('=') + 1));

        HttpRequest firstMe = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/me"))
                .timeout(Duration.ofSeconds(20))
                .header("Cookie", cookie)
                .GET()
                .build();
        assertThat(http.send(firstMe, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(200);

        Thread.sleep(1300);
        HttpRequest expiredMe = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/me"))
                .timeout(Duration.ofSeconds(20))
                .header("Cookie", cookie)
                .GET()
                .build();
        assertThat(http.send(expiredMe, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
        Integer active = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM auth_sessions WHERE token_hash = ? AND revoked_at IS NULL",
                Integer.class, tokenHash);
        assertThat(active).isZero();
    }
}
