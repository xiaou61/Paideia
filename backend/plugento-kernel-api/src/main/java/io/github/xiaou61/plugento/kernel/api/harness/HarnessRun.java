package io.github.xiaou61.plugento.kernel.api.harness;

/** 一次进行中的 Harness 运行句柄，支持人工确认后恢复与取消。 */
public interface HarnessRun {

    void resume(boolean approved);

    void cancel();
}
