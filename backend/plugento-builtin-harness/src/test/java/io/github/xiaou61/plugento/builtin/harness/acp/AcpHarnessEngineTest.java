package io.github.xiaou61.plugento.builtin.harness.acp;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEvent;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessRequest;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessRun;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AcpHarnessEngineTest {

    @Test
    @DisplayName("ACP 适配器：spawn fake agent → initialize → session/new → prompt → 流式文本归一化")
    void streamsAgentMessageChunksFromFakeAcpAgent() throws Exception {
        Path script = Path.of("src/test/resources/fake_acp_agent.py").toAbsolutePath();
        AcpHarnessEngine engine = new AcpHarnessEngine(
                List.of("python", script.toString()), Path.of("").toAbsolutePath());

        List<HarnessEvent> events = new ArrayList<>();
        CountDownLatch done = new CountDownLatch(1);
        HarnessRequest request = new HarnessRequest(
                "1", "1", "1", "你是助手", null,
                List.of(new ChatMessage("user", "你好")), List.of(), null, null);
        HarnessRun run = engine.start(request, event -> {
            synchronized (events) {
                events.add(event);
            }
            if (event instanceof HarnessEvent.RunCompleted || event instanceof HarnessEvent.RunFailed) {
                done.countDown();
            }
        });
        assertThat(done.await(15, TimeUnit.SECONDS)).as("ACP run 应在 15 秒内完成").isTrue();
        run.cancel();

        StringBuilder text = new StringBuilder();
        String finalText = null;
        for (HarnessEvent event : events) {
            if (event instanceof HarnessEvent.TextDelta delta) {
                text.append(delta.text());
            }
            if (event instanceof HarnessEvent.RunCompleted completed) {
                finalText = completed.finalText();
            }
        }
        assertThat(text.toString()).isEqualTo("ACP 你好");
        assertThat(finalText).isEqualTo("ACP 你好");
    }
}
