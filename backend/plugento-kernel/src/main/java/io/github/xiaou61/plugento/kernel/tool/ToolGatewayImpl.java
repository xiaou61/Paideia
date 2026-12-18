package io.github.xiaou61.plugento.kernel.tool;

import io.github.xiaou61.plugento.kernel.api.core.ArtifactRef;
import io.github.xiaou61.plugento.kernel.api.core.ToolCall;
import io.github.xiaou61.plugento.kernel.api.core.ToolResult;
import io.github.xiaou61.plugento.kernel.api.extension.TrustLevel;
import io.github.xiaou61.plugento.kernel.api.tool.ToolGateway;
import io.github.xiaou61.plugento.kernel.api.tool.ToolProvider;
import io.github.xiaou61.plugento.kernel.application.ArtifactCollector;
import io.github.xiaou61.plugento.kernel.event.RunEventHub;
import io.github.xiaou61.plugento.kernel.persistence.RunMapper;
import io.github.xiaou61.plugento.kernel.persistence.RunRow;
import io.github.xiaou61.plugento.kernel.persistence.RunStepMapper;
import io.github.xiaou61.plugento.kernel.persistence.RunStepRow;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 工具网关：所有工具调用都必须经过这里——策略判定（只读仅 builtin/verified 自动执行）、
 * 人工确认、run_steps 落库、事件推送与产出收集。
 */
@Service
public class ToolGatewayImpl implements ToolGateway {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final ToolRegistry toolRegistry;
    private final RunMapper runMapper;
    private final RunStepMapper runStepMapper;
    private final RunEventHub runEventHub;
    private final ConfirmationGate confirmationGate;
    private final ArtifactCollector artifactCollector;

    public ToolGatewayImpl(ToolRegistry toolRegistry,
            RunMapper runMapper,
            RunStepMapper runStepMapper,
            RunEventHub runEventHub,
            ConfirmationGate confirmationGate,
            ArtifactCollector artifactCollector) {
        this.toolRegistry = toolRegistry;
        this.runMapper = runMapper;
        this.runStepMapper = runStepMapper;
        this.runEventHub = runEventHub;
        this.confirmationGate = confirmationGate;
        this.artifactCollector = artifactCollector;
    }

    @Override
    public ToolResult invoke(String runIdText, String workspaceIdText, ToolCall call) {
        long runId;
        long workspaceId;
        try {
            runId = Long.parseLong(runIdText);
            workspaceId = Long.parseLong(workspaceIdText);
        } catch (NumberFormatException e) {
            return new ToolResult(call.id(), "工具调用上下文无效", true, List.of());
        }
        RunRow run = runMapper.findById(runId).orElse(null);
        if (run == null) {
            return new ToolResult(call.id(), "Run 不存在", true, List.of());
        }
        var resolvedOpt = toolRegistry.resolve(call.name());
        if (resolvedOpt.isEmpty()) {
            return new ToolResult(call.id(), "未知工具：" + call.name(), true, List.of());
        }
        ToolRegistry.Resolved resolved = resolvedOpt.get();
        boolean trusted = resolved.registration().trustLevel() != TrustLevel.COMMUNITY;
        boolean needsConfirmation = !(trusted && resolved.descriptor().readOnly());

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
            String message = e.getMessage() == null || e.getMessage().isBlank()
                    ? e.getClass().getSimpleName()
                    : e.getMessage();
            result = new ToolResult(call.id(), "工具执行失败：" + message, true, List.of());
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

    private void finishStep(long stepId, String status, String responseJson, String errorMessage, Instant finishedAt) {
        runStepMapper.finish(stepId, status, responseJson, errorMessage, finishedAt);
    }

    private static String requestJson(String argumentsJson) {
        try {
            if (argumentsJson != null && !argumentsJson.isBlank()) {
                JsonNode args = JSON.readTree(argumentsJson);
                return JSON.writeValueAsString(Map.of("arguments", args));
            }
        } catch (Exception ignored) {
            // 非 JSON 参数按原文保留
        }
        return rawJson(argumentsJson);
    }

    private static String rawJson(String value) {
        try {
            return JSON.writeValueAsString(Map.of("argumentsRaw", value == null ? "" : value));
        } catch (Exception e) {
            return "{}";
        }
    }

    private static String responseJson(ToolResult result) {
        try {
            return JSON.writeValueAsString(Map.of(
                    "content", result.content() == null ? "" : result.content(),
                    "error", result.error(),
                    "artifacts", result.artifacts()));
        } catch (Exception e) {
            return "{}";
        }
    }

    private static String deniedJson() {
        return "{\"denied\":true}";
    }
}
