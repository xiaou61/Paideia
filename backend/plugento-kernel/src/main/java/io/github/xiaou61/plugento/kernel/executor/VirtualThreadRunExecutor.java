package io.github.xiaou61.plugento.kernel.executor;

import io.github.xiaou61.plugento.kernel.api.executor.RunExecutor;
import org.springframework.stereotype.Component;

/** 默认执行器：每个 Run 使用一个虚拟线程，避免阻塞平台线程。 */
@Component
public class VirtualThreadRunExecutor implements RunExecutor {

    @Override
    public void execute(Runnable task) {
        Thread.ofVirtual().name("plugento-run").start(task);
    }
}
