package io.github.xiaou61.plugento.kernel.trace;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Trace 队列装配：配置了 Redis 就用 Redis Streams，否则使用有界内存队列（测试/本地）。 */
@Configuration(proxyBeanMethods = false)
public class TraceTransportConfiguration {

    @Bean(destroyMethod = "close")
    TraceTransport traceTransport(TraceProperties properties) {
        if (properties.getRedisUrl() != null && !properties.getRedisUrl().isBlank()) {
            return new RedisStreamTraceTransport(properties);
        }
        return new MemoryTraceTransport(properties.getQueueCapacity());
    }
}
