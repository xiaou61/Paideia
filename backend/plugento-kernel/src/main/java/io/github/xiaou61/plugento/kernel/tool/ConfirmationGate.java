package io.github.xiaou61.plugento.kernel.tool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * 工具人工确认的等待/答复登记处。Harness 的虚拟线程在这里阻塞等待，
 * 由 Web 的确认接口完成 future；取消 Run 时所有等待中的确认一律拒绝。
 */
@Component
public class ConfirmationGate {

    private record Pending(long runId, long stepId, String toolName, String argumentsJson,
            CompletableFuture<Boolean> future) {}

    private final Map<Long, Pending> pendingByStepId = new ConcurrentHashMap<>();

    public CompletableFuture<Boolean> await(long runId, long stepId, String toolName, String argumentsJson) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        pendingByStepId.put(stepId, new Pending(runId, stepId, toolName, argumentsJson, future));
        return future;
    }

    /** 答复一次确认；找不到对应等待项（已处理 / 不存在）时返回 false。 */
    public boolean decide(long runId, long stepId, boolean approve) {
        Pending pending = pendingByStepId.get(stepId);
        if (pending == null || pending.runId() != runId) {
            return false;
        }
        if (pendingByStepId.remove(stepId, pending)) {
            pending.future().complete(approve);
            return true;
        }
        return false;
    }

    public void rejectAllForRun(long runId) {
        for (Pending pending : pendingByStepId.values()) {
            if (pending.runId() == runId && pendingByStepId.remove(pending.stepId(), pending)) {
                pending.future().complete(false);
            }
        }
    }
}
