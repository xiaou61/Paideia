package io.github.xiaou61.plugento.kernel.api.executor;

/** 执行器槽位契约：决定 Run 任务在哪种执行环境中运行（虚拟线程 / 线程池 / 沙箱等）。 */
public interface RunExecutor {

    void execute(Runnable task);
}
