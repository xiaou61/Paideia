package io.github.xiaou61.plugento.kernel.tool;

import io.github.xiaou61.plugento.common.util.Errors;
import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.common.util.Numbers;
import io.github.xiaou61.plugento.kernel.api.core.ArtifactRef;
import io.github.xiaou61.plugento.kernel.api.core.ToolCall;
import io.github.xiaou61.plugento.kernel.api.core.ToolResult;
import io.github.xiaou61.plugento.kernel.api.extension.TrustLevel;
import io.github.xiaou61.plugento.kernel.api.policy.PolicyProvider;
import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import io.github.xiaou61.plugento.kernel.api.tool.ToolGateway;
import io.github.xiaou61.plugento.kernel.api.tool.ToolProvider;
import io.github.xiaou61.plugento.kernel.application.ArtifactCollector;
import io.github.xiaou61.plugento.kernel.event.RunEventHub;
import io.github.xiaou61.plugento.kernel.persistence.RunMapper;
import io.github.xiaou61.plugento.kernel.persistence.RunRow;
import io.github.xiaou61.plugento.kernel.persistence.RunStepMapper;
import io.github.xiaou61.plugento.kernel.persistence.RunStepRow;
import io.github.xiaou61.plugento.kernel.slot.SlotRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/**
 * 工具网关：所有工具调用都必须经过这里——策略判定（只读仅 builtin/verified 自动执行）、
 * 人工确认、run_steps 落库、事件推送与产出收集。
 */
@Service
public class ToolGatewayImpl implements ToolGateway {

    private final ToolRegistry toolRegistry;
    private final RunMapper runMapper;
    private final RunStepMapper runStepMapper;
    private final RunEventHub runEventHub;
    private final ConfirmationGate confirmationGate;
    private final ArtifactCollector artifactCollector;
    private final SlotRegistry slotRegistry;

    public ToolGatewayImpl(ToolRegistry toolRegistry,
            RunMapper runMapper,
            RunStepMapper runStepMapper,
            RunEventHub runEventHub,
            ConfirmationGate confirmationGate,
            ArtifactCollector artifactCollector,
            SlotRegistry slotRegistry) {
        this.toolRegistry = toolRegistry;
        this.runMapper = runMapper;
        this.runStepMapper = runStepMapper;
        this.runEventHub = runEventHub;
        this.confirmationGate = confirmationGate;
        this.artifactCollector = artifactCollector;
        this.slotRegistry = slotRegistry;
    }

    @Override
    public ToolResult invoke(String runIdText, String workspaceIdText, ToolCall call) {
        Long runIdValue = Numbers.parseLongOrNull(runIdText);
        Long workspaceIdValue = Numbers.parseLongOrNull(workspaceIdText);
        if (runIdValue == null || workspaceIdValue == null) {
            return new ToolResult(call.id(), "工具调用上下文无效", true, List.of());
        }
        long runId = runIdValue;
        long workspaceId = workspaceIdValue;
        RunRow run = runMapper.findById(runId).orElse(null);
        if (run == null) {
            return new ToolResult(call.id(), "Run 不存在", true, List.of());
        }
        var resolvedOpt = toolRegistry.resolve(call.name());
        if (resolvedOpt.isEmpty()) {
            return new ToolResult(call.id(), "未知工具：" + call.name(), true, List.of());
        }
        ToolRegistry.Resolved resolved = resolvedOpt.get();
        boolean needsConfirmation = policyRequiresConfirmation(
                resolved.registration().trustLevel(), resolved.descriptor());

        Instant startedAt = Instant.now();
        RunStepRow step = new RunStepRow();
        step.runId = runId;
        step.seq = runStepMapper.nextSeq(runId);
        step.type = "TOOL_CALL";
        step.toolName = call.name();
        step.requestJson = requestJson(call.argumentsJson());
        step.status = "RUNNING";
        step.startedAt = startedAt;
        runStepMapper.insert(step);
        long stepId = step.id;

        if (needsConfirmation) {
            runMapper.updateStatus(runId, "WAITING_CONFIRMATION");
            runEventHub.publish(runId, "confirmation.required", Map.of(
                    "stepId", stepId,
                    "toolName", call.name(),
                    "argumentsJson", call.argumentsJson() == null ? "" : call.argumentsJson()));
            CompletableFuture<Boolean> decision = confirmationGate.await(
                    runId, stepId, call.name(), call.argumentsJson());
            boolean approved;
            try {
                approved = decision.get(10, TimeUnit.MINUTES);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                approved = false;
            } catch (Exception e) {
                approved = false;
            }
            String currentStatus = runMapper.findById(runId).map(row -> row.status).orElse("");
            if ("CANCELLED".equals(currentStatus)) {
                finishStep(stepId, "CANCELLED", null, "用户取消", Instant.now());
                runEventHub.publish(runId, "tool.finished",
                        Map.of("stepId", stepId, "toolName", call.name(), "error", true));
                return new ToolResult(call.id(), "运行已取消", true, List.of());
            }
            if (!approved) {
                finishStep(stepId, "DENIED", deniedJson(), "用户拒绝执行", Instant.now());
                runEventHub.publish(runId, "tool.finished",
                        Map.of("stepId", stepId, "toolName", call.name(), "error", true));
                return new ToolResult(call.id(), "用户拒绝执行该工具调用", true, List.of());
            }
            if ("WAITING_CONFIRMATION".equals(currentStatus)) {
                runMapper.updateStatus(runId, "RUNNING");
            }
        }

        runEventHub.publish(runId, "tool.started", Map.of(
                "stepId", stepId,
                "toolName", call.name(),
                "argumentsJson", call.argumentsJson() == null ? "" : call.argumentsJson()));

        ToolResult result;
        try {
            ToolProvider provider = resolved.registration().provider();
            ToolResult raw = provider.invoke(call.name(), call.argumentsJson());
            List<ArtifactRef> artifacts = raw.artifacts();
            if (!raw.error() && !artifacts.isEmpty()) {
                artifacts = artifactCollector.collect(workspaceId, run.sessionId, runId, artifacts);
            }
            result = new ToolResult(call.id(), raw.content(), raw.error(), artifacts);
        } catch (RuntimeException e) {
            result = new ToolResult(call.id(), "工具执行失败：" + Errors.message(e), true, List.of());
        }

        if (result.error()) {
            finishStep(stepId, "FAILED", responseJson(result), result.content(), Instant.now());
        } else {
            finishStep(stepId, "SUCCESS", responseJson(result), null, Instant.now());
        }
        runEventHub.publish(runId, "tool.finished", Map.of(
                "stepId", stepId,
                "toolName", call.name(),
                "error", result.error()));
        return result;
    }


    private boolean policyRequiresConfirmation(TrustLevel trustLevel,
            io.github.xiaou61.plugento.kernel.api.core.ToolDescriptor descriptor) {
        try {
            return slotRegistry.get(SlotType.POLICY, PolicyProvider.class)
                    .requiresConfirmation(trustLevel, descriptor);
        } catch (RuntimeException e) {
            return !(trustLevel != null && trustLevel != TrustLevel.COMMUNITY
                    && descriptor != null && descriptor.readOnly());
        }
    }

    private void finishStep(long stepId, String status, String responseJson, String errorMessage, Instant finishedAt) {
        runStepMapper.finish(stepId, status, responseJson, errorMessage, finishedAt);
    }

    private static String requestJson(String argumentsJson) {
        try {
            if (argumentsJson != null && !argumentsJson.isBlank()) {
                JsonNode args = Json.mapper().readTree(argumentsJson);
                return Json.stringify(Map.of("arguments", args));
            }
        } catch (Exception ignored) {
            // 非 JSON 参数按原文保留
        }
        return rawJson(argumentsJson);
    }

    private static String rawJson(String value) {
        return Json.stringifyOrFallback(Map.of("argumentsRaw", value == null ? "" : value), "{}");
    }

    private static String responseJson(ToolResult result) {
        return Json.stringifyOrFallback(Map.of(
                "content", result.content() == null ? "" : result.content(),
                "error", result.error(),
                "artifacts", result.artifacts()), "{}");
    }

    private static String deniedJson() {
        return "{\"denied\":true}";
    }
}
