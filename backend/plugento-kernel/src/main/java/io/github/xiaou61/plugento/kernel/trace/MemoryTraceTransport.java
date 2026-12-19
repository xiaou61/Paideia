package io.github.xiaou61.plugento.kernel.trace;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** 有界内存队列：单元/集成测试或未配置 Redis 时使用，语义与 Redis Streams 一致。 */
public class MemoryTraceTransport implements TraceTransport {

    private final ArrayBlockingQueue<QueuedMessage> queue;
    private final AtomicLong sequence = new AtomicLong();

    public MemoryTraceTransport(int capacity) {
        this.queue = new ArrayBlockingQueue<>(Math.max(10, capacity));
    }

    @Override
    public boolean publish(String envelopeJson) {
        return queue.offer(new QueuedMessage("m-" + sequence.incrementAndGet(), envelopeJson));
    }

    @Override
    public List<QueuedMessage> poll(int max, long timeoutMs) {
        List<QueuedMessage> out = new ArrayList<>();
        try {
            QueuedMessage first = queue.poll(Math.max(1, timeoutMs), TimeUnit.MILLISECONDS);
            if (first == null) {
                return out;
            }
            out.add(first);
            queue.drainTo(out, Math.max(0, max - 1));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return out;
    }

    @Override
    public void ack(List<QueuedMessage> messages) {
        // 内存队列在 poll 时已移除，ack 为幂等空操作
    }

    public int size() {
        return queue.size();
    }
}
