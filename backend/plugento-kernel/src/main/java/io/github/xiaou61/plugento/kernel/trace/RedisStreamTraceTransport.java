package io.github.xiaou61.plugento.kernel.trace;

import io.lettuce.core.Consumer;
import io.lettuce.core.RedisClient;
import io.lettuce.core.StreamMessage;
import io.lettuce.core.XAutoClaimArgs;
import io.lettuce.core.XGroupCreateArgs;
import io.lettuce.core.XReadArgs;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import io.lettuce.core.models.stream.ClaimedMessages;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Redis Streams 传输：XADD 入队，Consumer Group + XAUTOCLAIM 消费，批量落库后 XACK。 */
public class RedisStreamTraceTransport implements TraceTransport {

    private static final Logger log = LoggerFactory.getLogger(RedisStreamTraceTransport.class);
    private static final long MAX_STREAM_LENGTH = 200_000L;

    private final TraceProperties properties;
    private RedisClient client;
    private StatefulRedisConnection<String, String> connection;
    private RedisCommands<String, String> commands;

    public RedisStreamTraceTransport(TraceProperties properties) {
        this.properties = properties;
    }

    private synchronized RedisCommands<String, String> commands() {
        if (connection == null || !connection.isOpen()) {
            connect();
        }
        return commands;
    }

    private void connect() {
        if (client == null) {
            client = RedisClient.create(properties.getRedisUrl());
        }
        connection = client.connect();
        commands = connection.sync();
        try {
            commands.xgroupCreate(
                    XReadArgs.StreamOffset.from(properties.getStreamKey(), "0"),
                    properties.getConsumerGroup(),
                    XGroupCreateArgs.Builder.mkstream());
        } catch (RuntimeException e) {
            String message = e.getMessage() == null ? "" : e.getMessage();
            if (!message.contains("BUSYGROUP")) {
                log.debug("创建 Redis Stream 消费组（已存在可忽略）：{}", message);
            }
        }
    }

    @Override
    public boolean publish(String envelopeJson) {
        try {
            RedisCommands<String, String> cmd = commands();
            cmd.xadd(properties.getStreamKey(), Map.of("payload", envelopeJson));
            return true;
        } catch (RuntimeException e) {
            log.warn("写入 Redis Stream 失败：{}", e.getMessage());
            synchronized (this) {
                closeQuietly();
            }
            return false;
        }
    }

    @Override
    public List<QueuedMessage> poll(int max, long timeoutMs) {
        List<QueuedMessage> out = new ArrayList<>();
        try {
            RedisCommands<String, String> cmd = commands();
            List<StreamMessage<String, String>> messages = cmd.xreadgroup(
                    Consumer.from(properties.getConsumerGroup(), properties.getConsumerName()),
                    XReadArgs.Builder.count(max).block(timeoutMs),
                    XReadArgs.StreamOffset.lastConsumed(properties.getStreamKey()));
            if (messages == null) {
                return out;
            }
            for (StreamMessage<String, String> message : messages) {
                String payload = message.getBody().get("payload");
                if (payload != null) {
                    out.add(new QueuedMessage(message.getId(), payload));
                }
            }
        } catch (RuntimeException e) {
            log.warn("读取 Redis Stream 失败：{}", e.getMessage());
            synchronized (this) {
                closeQuietly();
            }
        }
        return out;
    }

    @Override
    public void ack(List<QueuedMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        try {
            String[] ids = messages.stream().map(QueuedMessage::id).toArray(String[]::new);
            commands().xack(properties.getStreamKey(), properties.getConsumerGroup(), ids);
            commands().xtrim(properties.getStreamKey(), true, MAX_STREAM_LENGTH);
        } catch (RuntimeException e) {
            log.warn("确认 Redis Stream 消息失败：{}", e.getMessage());
        }
    }

    @Override
    public void reclaimPending() {
        try {
            RedisCommands<String, String> cmd = commands();
            ClaimedMessages<String, String> claimed = cmd.xautoclaim(
                    properties.getStreamKey(),
                    XAutoClaimArgs.Builder.<String>xautoclaim(
                            Consumer.from(properties.getConsumerGroup(), properties.getConsumerName()),
                            60_000L, "0-0"));
            if (claimed != null && claimed.getMessages() != null && !claimed.getMessages().isEmpty()) {
                log.info("已接管 {} 条待处理 trace 消息", claimed.getMessages().size());
            }
        } catch (RuntimeException e) {
            log.debug("XAUTOCLAIM 跳过：{}", e.getMessage());
        }
    }

    @Override
    public synchronized void close() {
        closeQuietly();
        if (client != null) {
            try {
                client.shutdown();
            } catch (RuntimeException ignored) {
                // 关闭尽力而为
            }
            client = null;
        }
    }

    private void closeQuietly() {
        if (connection != null) {
            try {
                connection.close();
            } catch (RuntimeException ignored) {
                // 连接已断
            }
        }
        connection = null;
        commands = null;
    }
}
