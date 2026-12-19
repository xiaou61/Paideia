package io.github.xiaou61.plugento.kernel.trace;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** 定时执行 Trace 分级保留清理，避免高并发下追踪表无限增长。 */
@Component
public class TraceRetentionScheduler implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TraceRetentionScheduler.class);

    private final TraceRetentionService retentionService;
    private final TraceProperties properties;
    private volatile boolean running = true;
    private Thread schedulerThread;

    public TraceRetentionScheduler(TraceRetentionService retentionService, TraceProperties properties) {
        this.retentionService = retentionService;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.isEnabled()) {
            return;
        }
        schedulerThread = Thread.ofVirtual().name("plugento-trace-retention").start(() -> {
            long intervalMillis = Math.max(1, properties.getCleanupIntervalMinutes()) * 60_000L;
            while (running) {
                try {
                    Thread.sleep(intervalMillis);
                    var result = retentionService.cleanup();
                    if (result.clearedSpanPayloads() > 0 || result.deletedEvents() > 0
                            || result.deletedSpans() > 0 || result.deletedRuns() > 0) {
                        log.info("Trace 保留清理完成：{}", result);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (RuntimeException e) {
                    log.warn("Trace 保留清理失败：{}", e.getMessage());
                }
            }
        });
    }

    @PreDestroy
    public void stop() {
        running = false;
        if (schedulerThread != null) {
            schedulerThread.interrupt();
        }
    }
}
