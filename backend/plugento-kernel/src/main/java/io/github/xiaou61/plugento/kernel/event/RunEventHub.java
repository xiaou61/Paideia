package io.github.xiaou61.plugento.kernel.event;

import io.github.xiaou61.plugento.kernel.api.chat.RunStreamEvent;
import io.github.xiaou61.plugento.kernel.api.chat.RunSubscription;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

/**
 * 一次 Run 的 SSE 事件缓冲与订阅：先回放历史事件，再接实时事件。
 * 事件在内存里按 runId 缓冲（Step 1）；收到 run.finished 时通知订阅者并释放。
 */
@Component
public class RunEventHub {

    private static final class Buffer {
        long nextSeq = 1;
        boolean finished;
        final List<RunStreamEvent> history = new ArrayList<>();
        final List<Consumer<RunStreamEvent>> subscribers = new ArrayList<>();
    }

    private final Map<Long, Buffer> runs = new HashMap<>();

    public void publish(long runId, String type, Map<String, Object> data) {
        RunStreamEvent event;
        List<Consumer<RunStreamEvent>> snapshot;
        synchronized (this) {
            Buffer buffer = runs.computeIfAbsent(runId, id -> new Buffer());
            event = new RunStreamEvent(buffer.nextSeq++, type, data == null ? Map.of() : data);
            buffer.history.add(event);
            snapshot = List.copyOf(buffer.subscribers);
            if ("run.finished".equals(type)) {
                buffer.finished = true;
                buffer.subscribers.clear();
            }
        }
        for (Consumer<RunStreamEvent> subscriber : snapshot) {
            try {
                subscriber.accept(event);
            } catch (RuntimeException ignored) {
                // 单个订阅者失败不影响其它订阅者
            }
        }
    }

    public RunSubscription subscribe(long runId, long afterSeq, Consumer<RunStreamEvent> listener) {
        List<RunStreamEvent> replay;
        synchronized (this) {
            Buffer buffer = runs.computeIfAbsent(runId, id -> new Buffer());
            replay = buffer.history.stream().filter(e -> e.seq() > afterSeq).toList();
            if (!buffer.finished) {
                buffer.subscribers.add(listener);
            }
        }
        for (RunStreamEvent event : replay) {
            listener.accept(event);
        }
        return () -> {
            synchronized (this) {
                Buffer buffer = runs.get(runId);
                if (buffer != null) {
                    buffer.subscribers.remove(listener);
                }
            }
        };
    }
}
