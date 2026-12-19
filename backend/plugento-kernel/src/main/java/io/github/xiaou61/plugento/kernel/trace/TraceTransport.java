package io.github.xiaou61.plugento.kernel.trace;

import java.util.List;

/** Trace 异步队列传输：生产使用 Redis Streams，测试/无 Redis 时使用有界内存队列。 */
public interface TraceTransport extends AutoCloseable {

    record QueuedMessage(String id, String payload) {}

    boolean publish(String envelopeJson);

    List<QueuedMessage> poll(int max, long timeoutMs);

    void ack(List<QueuedMessage> messages);

    default void reclaimPending() {}

    @Override
    default void close() {}
}
