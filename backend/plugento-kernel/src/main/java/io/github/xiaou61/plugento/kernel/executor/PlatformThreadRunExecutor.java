package io.github.xiaou61.plugento.kernel.executor;

import io.github.xiaou61.plugento.kernel.api.executor.RunExecutor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 平台线程池执行器：固定 8 个守护平台线程，便于对照虚拟线程或在受限环境回退。 */
public class PlatformThreadRunExecutor implements RunExecutor {

    private final ExecutorService pool = Executors.newFixedThreadPool(8, runnable -> {
        Thread thread = new Thread(runnable, "plugento-run-platform");
        thread.setDaemon(true);
        return thread;
    });

    @Override
    public void execute(Runnable task) {
        pool.execute(task);
    }
}
