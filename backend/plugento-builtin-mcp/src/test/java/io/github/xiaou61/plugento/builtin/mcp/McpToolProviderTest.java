package io.github.xiaou61.plugento.builtin.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xiaou61.plugento.kernel.api.mcp.McpCallResult;
import io.github.xiaou61.plugento.kernel.api.mcp.McpHost;
import io.github.xiaou61.plugento.kernel.api.mcp.McpServerSpec;
import io.github.xiaou61.plugento.kernel.api.mcp.McpSession;
import io.github.xiaou61.plugento.kernel.api.mcp.McpToolDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class McpToolProviderTest {

    @Test
    void mergesExtensionConfigEnvAndReconnectsAfterReset() {
        List<McpServerSpec> specs = new ArrayList<>();
        AtomicReference<String> configValue = new AtomicReference<>("500");
        McpHost host = spec -> {
            specs.add(spec);
            return new FakeSession();
        };
        McpServerSpec base = new McpServerSpec("demo", "python", List.of("server.py"), ".",
                Map.of("PLUGENTO_ARTIFACT_DIR", "/tmp/artifacts"), 30);
        McpToolProvider provider = new McpToolProvider(host, base, "demo",
                id -> Map.of("PLUGENTO_CONFIG_maxTextLength", configValue.get()));

        provider.listTools();
        assertThat(specs).hasSize(1);
        assertThat(specs.get(0).env())
                .containsEntry("PLUGENTO_ARTIFACT_DIR", "/tmp/artifacts")
                .containsEntry("PLUGENTO_CONFIG_maxTextLength", "500");

        configValue.set("900");
        provider.reset();
        provider.listTools();
        assertThat(specs).hasSize(2);
        assertThat(specs.get(1).env()).containsEntry("PLUGENTO_CONFIG_maxTextLength", "900");
    }

    private static final class FakeSession implements McpSession {
        @Override
        public List<McpToolDefinition> listTools() {
            return List.of(new McpToolDefinition("ping", "ping", "{\"type\":\"object\"}", true, false));
        }

        @Override
        public McpCallResult callTool(String toolName, String argumentsJson) {
            return new McpCallResult("ok", false, List.of());
        }

        @Override
        public boolean isAlive() {
            return true;
        }

        @Override
        public void close() {
        }
    }
}
