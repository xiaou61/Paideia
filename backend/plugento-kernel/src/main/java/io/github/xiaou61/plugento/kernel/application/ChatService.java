package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.common.util.Errors;
import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.common.util.Texts;
import io.github.xiaou61.plugento.kernel.api.chat.ChatApi;
import io.github.xiaou61.plugento.kernel.api.chat.MessageView;
import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import io.github.xiaou61.plugento.kernel.api.chat.RunStreamEvent;
import io.github.xiaou61.plugento.kernel.api.chat.RunSubscription;
import io.github.xiaou61.plugento.kernel.api.chat.RunView;
import io.github.xiaou61.plugento.kernel.api.chat.SessionDetail;
import io.github.xiaou61.plugento.kernel.api.chat.SessionView;
import io.github.xiaou61.plugento.kernel.api.chat.SkillView;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import io.github.xiaou61.plugento.kernel.api.context.ContextProvider;
import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import io.github.xiaou61.plugento.kernel.api.telemetry.TelemetryExporter;
import io.github.xiaou61.plugento.kernel.api.core.ToolDescriptor;
import io.github.xiaou61.plugento.kernel.api.execution.AgentExecutionPort;
import io.github.xiaou61.plugento.kernel.api.execution.AgentExecutionRequest;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEngine;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEvent;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessRequest;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessRun;
import io.github.xiaou61.plugento.kernel.api.model.ModelGateway;
import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import io.github.xiaou61.plugento.kernel.api.storage.FileStorage;
import io.github.xiaou61.plugento.kernel.api.tool.ToolGateway;
import io.github.xiaou61.plugento.kernel.api.trace.TraceRecorder;
import io.github.xiaou61.plugento.kernel.event.RunEventHub;
import io.github.xiaou61.plugento.kernel.extension.ExtensionManager;
import io.github.xiaou61.plugento.kernel.persistence.AgentProfileMapper;
import io.github.xiaou61.plugento.kernel.persistence.AgentProfileRow;
import io.github.xiaou61.plugento.kernel.persistence.FileMapper;
import io.github.xiaou61.plugento.kernel.persistence.FileRow;
import io.github.xiaou61.plugento.kernel.persistence.MessageMapper;
import io.github.xiaou61.plugento.kernel.persistence.MessageRow;
import io.github.xiaou61.plugento.kernel.persistence.RunMapper;
import io.github.xiaou61.plugento.kernel.persistence.RunRow;
import io.github.xiaou61.plugento.kernel.persistence.SessionMapper;
import io.github.xiaou61.plugento.kernel.persistence.SessionRow;
import io.github.xiaou61.plugento.kernel.persistence.SkillMapper;
import io.github.xiaou61.plugento.kernel.persistence.SkillRow;
import io.github.xiaou61.plugento.kernel.slot.SlotRegistry;
import io.github.xiaou61.plugento.kernel.tool.ConfirmationGate;
import io.github.xiaou61.plugento.kernel.tool.ToolRegistry;
import io.github.xiaou61.plugento.kernel.trace.TraceIds;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;

/** 会话与 Run 用例：状态机、步骤落库、Harness 调度与确认的组合层。 */
@Service
public class ChatService implements ChatApi {

    private static final class ActiveRun {
        final AtomicBoolean cancelled = new AtomicBoolean();
        final AtomicInteger promptTokens = new AtomicInteger();
        final AtomicInteger completionTokens = new AtomicInteger();
        volatile HarnessRun handle;
        long workspaceId;
        Long sessionId;
        String traceId;
        int llmSeq;
        String llmSpanId;
        Instant llmStartedAt;
        String llmRequestJson;
        boolean finished;
        final Map<String, Integer> toolStepIds = new ConcurrentHashMap<>();
    }

    private final SessionMapper sessionMapper;
    private final MessageMapper messageMapper;
    private final RunMapper runMapper;
    private final TraceRecorder traceRecorder;
    private final FileMapper fileMapper;
    private final SlotRegistry slotRegistry;
    private final ModelGateway modelGateway;
    private final ToolGateway toolGateway;
    private final ToolRegistry toolRegistry;
    private final ExtensionManager extensionManager;
    private final SkillMapper skillMapper;
    private final AgentProfileMapper agentProfileMapper;
    private final ConfirmationGate confirmationGate;
    private final ContextBuilder contextBuilder;
    private final RunEventHub runEventHub;
    private final List<AgentExecutionPort> executionPorts;
    private final Map<Long, ActiveRun> activeRuns = new ConcurrentHashMap<>();

    public ChatService(SessionMapper sessionMapper,
            MessageMapper messageMapper,
            RunMapper runMapper,
            TraceRecorder traceRecorder,
            FileMapper fileMapper,
            SlotRegistry slotRegistry,
            ModelGateway modelGateway,
            ToolGateway toolGateway,
            ToolRegistry toolRegistry,
            ExtensionManager extensionManager,
            SkillMapper skillMapper,
            AgentProfileMapper agentProfileMapper,
            ConfirmationGate confirmationGate,
            ContextBuilder contextBuilder,
            RunEventHub runEventHub,
            List<AgentExecutionPort> executionPorts) {
        this.sessionMapper = sessionMapper;
        this.messageMapper = messageMapper;
        this.runMapper = runMapper;
        this.traceRecorder = traceRecorder;
        this.fileMapper = fileMapper;
        this.slotRegistry = slotRegistry;
        this.modelGateway = modelGateway;
        this.toolGateway = toolGateway;
        this.toolRegistry = toolRegistry;
        this.extensionManager = extensionManager;
        this.skillMapper = skillMapper;
        this.agentProfileMapper = agentProfileMapper;
        this.confirmationGate = confirmationGate;
        this.contextBuilder = contextBuilder;
        this.runEventHub = runEventHub;
        this.executionPorts = executionPorts == null ? List.of() : List.copyOf(executionPorts);
    }

    @Override
    public SessionView createSession(long workspaceId, long userId, String title, Long agentProfileId,
            Long externalRuntimeId) {
        String finalTitle = title == null || title.isBlank() ? "新会话" : title.trim();
        if (finalTitle.length() > 200) {
            finalTitle = finalTitle.substring(0, 200);
        }
        Long resolvedAgentId = null;
        Long resolvedRuntimeId = null;
        String agentKind = "NATIVE";
        if (externalRuntimeId != null) {
            if (agentProfileId != null) {
                throw new IllegalArgumentException("只能选择一个 Agent");
            }
            AgentExecutionPort port = findExecutionPort("EXTERNAL");
            if (port == null || !port.isAvailable(workspaceId, externalRuntimeId)) {
                throw new IllegalArgumentException("外部 Agent 不存在或未启用");
            }
            resolvedRuntimeId = externalRuntimeId;
            agentKind = "EXTERNAL";
        } else if (agentProfileId != null) {
            AgentProfileRow agent = agentProfileMapper.findById(agentProfileId, workspaceId)
                    .orElseThrow(() -> new NotFoundException("Agent 不存在"));
            if (agent.enabled != null && !agent.enabled) {
                throw new IllegalArgumentException("Agent 已停用");
            }
            resolvedAgentId = agent.id;
        } else {
            resolvedAgentId = agentProfileMapper.findDefaultByWorkspace(workspaceId)
                    .map(agent -> agent.id).orElse(null);
        }
        Instant now = Instant.now();
        SessionRow row = new SessionRow();
        row.workspaceId = workspaceId;
        row.userId = userId;
        row.agentProfileId = resolvedAgentId;
        row.agentKind = agentKind;
        row.externalRuntimeId = resolvedRuntimeId;
        row.title = finalTitle;
        row.createdAt = now;
        row.updatedAt = now;
        sessionMapper.insert(row);
        return toView(row);
    }

    @Override
    public PageResult<SessionView> listSessions(long workspaceId, long userId, PageQuery query) {
        long total = sessionMapper.countOwned(workspaceId, userId);
        List<SessionView> items = sessionMapper
                .listOwnedPage(workspaceId, userId, query.size(), query.offset())
                .stream().map(this::toView).toList();
        return PageResult.of(items, total, query);
    }

    @Override
    public SessionDetail getSession(long workspaceId, long userId, long sessionId) {
        SessionRow session = requireOwnedSession(workspaceId, userId, sessionId);
        List<MessageView> messages = messageMapper.listBySession(sessionId).stream()
                .map(row -> new MessageView(row.id, row.role, row.content, row.runId, row.createdAt))
                .toList();
        return new SessionDetail(toView(session), messages);
    }

    @Override
    public void deleteSession(long workspaceId, long userId, long sessionId) {
        if (sessionMapper.deleteOwned(sessionId, workspaceId, userId) == 0) {
            throw new NotFoundException("会话不存在");
        }
    }

    @Override
    public List<SkillView> listSkills(long workspaceId) {
        List<SkillView> out = new ArrayList<>();
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (ExtensionManager.PluginSkill skill : extensionManager.skills()) {
            keys.add(skill.key());
            out.add(new SkillView(skill.key(), skill.name(), skill.description()));
        }
        for (SkillRow row : skillMapper.listEnabledByWorkspace(workspaceId)) {
            if (keys.add(row.skillKey)) {
                out.add(new SkillView(row.skillKey, row.name, row.description == null ? "" : row.description));
            }
        }
        return out;
    }

    @Override
    public RunView startRun(long workspaceId, long userId, long sessionId, String content,
            List<Long> attachmentIds, String skillKey) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("消息内容不能为空");
        }
        SessionRow session = requireOwnedSession(workspaceId, userId, sessionId);
        String agentKind = session.agentKind == null || session.agentKind.isBlank() ? "NATIVE" : session.agentKind;
        boolean nativeRun = "NATIVE".equalsIgnoreCase(agentKind);
        AgentProfileRow agentProfile = nativeRun ? resolveAgentProfile(workspaceId, session) : null;
        String skillPrompt = nativeRun ? buildSkillPrompt(workspaceId, agentProfile, skillKey) : null;
        Instant now = Instant.now();

        RunRow run = new RunRow();
        run.sessionId = sessionId;
        run.agentProfileId = agentProfile == null ? null : agentProfile.id;
        run.agentKind = nativeRun ? "NATIVE" : agentKind;
        run.externalRuntimeId = nativeRun ? null : session.externalRuntimeId;
        run.status = "PENDING";
        run.skillKey = nativeRun && skillKey != null && !skillKey.isBlank() ? skillKey.trim() : null;
        run.startedAt = now;
        runMapper.insert(run);

        MessageRow userMessage = new MessageRow();
        userMessage.sessionId = sessionId;
        userMessage.role = "USER";
        userMessage.content = content;
        userMessage.runId = run.id;
        userMessage.createdAt = now;
        messageMapper.insert(userMessage);
        sessionMapper.touch(sessionId, now);
        runMapper.updateStatus(run.id, "RUNNING");

        AttachedFiles attached = attachFiles(workspaceId, sessionId, run.id, attachmentIds);
        List<String> attachmentLines = attached.lines();
        ActiveRun active = new ActiveRun();
        activeRuns.put(run.id, active);

        List<ChatMessage> history = contextBuilder.toChatMessages(messageMapper.listBySession(sessionId));
        String traceId = TraceIds.traceId(run.id);
        active.workspaceId = workspaceId;
        active.sessionId = sessionId;
        active.traceId = traceId;
        active.llmSeq = traceRecorder.nextSeq(run.id);
        active.llmSpanId = traceRecorder.newSpanId();
        active.llmStartedAt = now;

        HarnessRequest nativeRequest = null;
        if (nativeRun) {
            ContextProvider contextProvider;
            try {
                contextProvider = slotRegistry.get(SlotType.CONTEXT, ContextProvider.class);
            } catch (RuntimeException e) {
                contextProvider = contextBuilder;
            }
            String basePrompt = agentProfile != null && agentProfile.systemPrompt != null
                    && !agentProfile.systemPrompt.isBlank()
                    ? agentProfile.systemPrompt
                    : contextProvider.systemPrompt();
            String modelProfileId = agentProfile != null && agentProfile.modelProfileId != null
                    ? String.valueOf(agentProfile.modelProfileId)
                    : null;
            String systemPrompt = contextProvider.buildSystemPrompt(basePrompt, skillPrompt, attachmentLines);
            List<ToolDescriptor> tools = toolRegistry.listDescriptors();
            nativeRequest = new HarnessRequest(
                    String.valueOf(run.id),
                    String.valueOf(sessionId),
                    String.valueOf(session.workspaceId),
                    systemPrompt,
                    modelProfileId,
                    history,
                    tools,
                    modelGateway,
                    toolGateway);
            Map<String, Object> requestPayload = new LinkedHashMap<>();
            requestPayload.put("systemPrompt", systemPrompt);
            requestPayload.put("messages", history);
            requestPayload.put("tools", tools.stream().map(ToolDescriptor::name).toList());
            active.llmRequestJson = Json.stringifyOrFallback(requestPayload, "{}");
        } else {
            Map<String, Object> requestPayload = new LinkedHashMap<>();
            requestPayload.put("agentKind", agentKind);
            requestPayload.put("refId", session.externalRuntimeId);
            requestPayload.put("messages", history);
            requestPayload.put("attachments", attached.attachments().stream()
                    .map(AgentExecutionRequest.Attachment::name).toList());
            active.llmRequestJson = Json.stringifyOrFallback(requestPayload, "{}");
        }

        traceRecorder.recordRun(new TraceRecorder.RunSummary(
                workspaceId, run.id, sessionId, traceId, "RUNNING", null, null, null, null,
                null, null, now, null, now, now));
        traceRecorder.recordEvent(new TraceRecorder.Event(
                java.util.UUID.randomUUID().toString(), workspaceId, run.id, traceId,
                active.llmSpanId, active.llmSeq, "run.started", "Run started", "RUNNING",
                Json.stringifyOrFallback(Map.of("sessionId", sessionId), "{}"), now));

        runEventHub.publish(run.id, "run.started",
                Map.of("runId", run.id, "sessionId", sessionId));

        HarnessEventSinkAdapter sink = new HarnessEventSinkAdapter(run.id, active);
        if (nativeRun) {
            try {
                HarnessEngine engine = slotRegistry.get(SlotType.HARNESS, HarnessEngine.class);
                HarnessRun handle = engine.start(nativeRequest, sink::onEvent);
                active.handle = handle;
                if (active.cancelled.get()) {
                    handle.cancel();
                }
            } catch (RuntimeException e) {
                finishFailed(run.id, active, "HARNESS_START_FAILED", Errors.message(e));
            }
        } else {
            AgentExecutionPort port = findExecutionPort(agentKind);
            Long refId = session.externalRuntimeId;
            if (port == null || refId == null || !port.isAvailable(workspaceId, refId)) {
                finishFailed(run.id, active, "AGENT_RUNTIME_UNAVAILABLE", "执行体未启用或连接器已停用");
            } else {
                try {
                    AgentExecutionRequest executionRequest = new AgentExecutionRequest(
                            workspaceId, sessionId, run.id, agentKind, refId, history, attached.attachments());
                    HarnessRun handle = port.start(executionRequest, sink::onEvent);
                    active.handle = handle;
                    if (active.cancelled.get()) {
                        handle.cancel();
                    }
                } catch (RuntimeException e) {
                    finishFailed(run.id, active, "AGENT_RUNTIME_START_FAILED", Errors.message(e));
                }
            }
        }

        RunRow latest = runMapper.findById(run.id).orElse(run);
        return toView(latest);
    }

    private record AttachedFiles(List<String> lines, List<AgentExecutionRequest.Attachment> attachments) {}

    private AttachedFiles attachFiles(long workspaceId, long sessionId, long runId, List<Long> attachmentIds) {
        if (attachmentIds == null || attachmentIds.isEmpty()) {
            return new AttachedFiles(List.of(), List.of());
        }
        List<Long> ids = attachmentIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return new AttachedFiles(List.of(), List.of());
        }
        List<FileRow> rows = fileMapper.findByIdsAndWorkspace(workspaceId, ids);
        if (rows.size() != ids.size()) {
            throw new IllegalArgumentException("附件不存在或不属于当前工作区");
        }
        FileStorage storage;
        try {
            storage = slotRegistry.get(SlotType.FILE_STORAGE, FileStorage.class);
        } catch (RuntimeException e) {
            storage = null;
        }
        List<String> lines = new ArrayList<>();
        List<AgentExecutionRequest.Attachment> attachments = new ArrayList<>();
        for (FileRow row : rows) {
            if (!"UPLOAD".equals(row.kind)) {
                throw new IllegalArgumentException("只能附加已上传的文件");
            }
            fileMapper.attachToRun(row.id, workspaceId, sessionId, runId);
            String path;
            try {
                path = storage == null ? row.storageKey : storage.pathOf(row.storageKey).toString();
            } catch (RuntimeException e) {
                path = row.storageKey;
            }
            lines.add(row.name + " → " + path);
            attachments.add(new AgentExecutionRequest.Attachment(row.name, path));
        }
        return new AttachedFiles(lines, attachments);
    }

    @Override
    public RunView getRun(long workspaceId, long userId, long runId) {
        RunRow run = requireOwnedRun(workspaceId, userId, runId);
        return toView(run);
    }

    @Override
    public void cancelRun(long workspaceId, long userId, long runId) {
        RunRow run = requireOwnedRun(workspaceId, userId, runId);
        if (isTerminal(run.status)) {
            return;
        }
        ActiveRun active = activeRuns.get(runId);
        if (active != null) {
            synchronized (active) {
                if (active.finished) {
                    return;
                }
                active.finished = true;
                active.cancelled.set(true);
            }
            confirmationGate.rejectAllForRun(runId);
            finishCancelled(runId, active);
            HarnessRun handle = active.handle;
            if (handle != null) {
                try {
                    handle.cancel();
                } catch (RuntimeException ignored) {
                    // 取消是尽力而为
                }
            }
            activeRuns.remove(runId);
        } else {
            confirmationGate.rejectAllForRun(runId);
            finishCancelledFromDb(runId);
        }
    }

    @Override
    public void confirmRun(long workspaceId, long userId, long runId, long stepId, boolean approve) {
        requireOwnedRun(workspaceId, userId, runId);
        confirmationGate.decide(runId, stepId, approve);
    }

    @Override
    public RunSubscription subscribeRun(long workspaceId, long userId, long runId, long afterSeq,
            Consumer<RunStreamEvent> listener) {
        requireOwnedRun(workspaceId, userId, runId);
        return runEventHub.subscribe(runId, afterSeq, listener);
    }

    private final class HarnessEventSinkAdapter {
        private final long runId;
        private final ActiveRun active;

        private HarnessEventSinkAdapter(long runId, ActiveRun active) {
            this.runId = runId;
            this.active = active;
        }

        void onEvent(HarnessEvent event) {
            if (active.cancelled.get()) {
                return;
            }
            switch (event) {
                case HarnessEvent.TextDelta delta -> runEventHub.publish(runId, "message.delta",
                        Map.of("text", delta.text() == null ? "" : delta.text()));
                case HarnessEvent.Usage usage -> {
                    active.promptTokens.addAndGet(usage.promptTokens());
                    active.completionTokens.addAndGet(usage.completionTokens());
                }
                case HarnessEvent.MessageDone ignored -> {
                    // 最终消息在 RunCompleted 统一落库并推 message.done
                }
                case HarnessEvent.RunCompleted completed ->
                        finishCompleted(runId, active, completed.finalText());
                case HarnessEvent.RunFailed failed ->
                        finishFailed(runId, active, "HARNESS_ERROR", failed.errorMessage());
                case HarnessEvent.ToolRequested requested -> {
                    int stepId = traceRecorder.nextSeq(runId);
                    if (requested.toolCallId() != null) {
                        active.toolStepIds.put(requested.toolCallId(), stepId);
                    }
                    runEventHub.publish(runId, "tool.started", Map.of(
                            "stepId", stepId,
                            "toolName", requested.toolName() == null ? "外部工具" : requested.toolName(),
                            "argumentsJson", requested.argumentsJson() == null ? "{}" : requested.argumentsJson()));
                }
                case HarnessEvent.ToolFinished finished -> {
                    Integer stepId = finished.toolCallId() == null
                            ? null : active.toolStepIds.remove(finished.toolCallId());
                    if (stepId != null) {
                        runEventHub.publish(runId, "tool.finished", Map.of(
                                "stepId", stepId, "error", finished.error()));
                    }
                }
            }
        }
    }

    private void finishCompleted(long runId, ActiveRun active, String finalText) {
        synchronized (active) {
            if (active.finished) {
                return;
            }
            active.finished = true;
        }
        Instant now = Instant.now();
        String text = finalText == null ? "" : finalText;
        if (!text.isEmpty()) {
            MessageRow assistant = new MessageRow();
            assistant.sessionId = sessionIdOf(runId);
            assistant.role = "ASSISTANT";
            assistant.content = text;
            assistant.runId = runId;
            assistant.createdAt = now;
            messageMapper.insert(assistant);
        }
        runMapper.updateFinished(runId, "COMPLETED", null, null,
                active.promptTokens.get(), active.completionTokens.get(), now);
        finishLlmSpan(runId, active, "SUCCESS", Map.of(
                "text", text,
                "promptTokens", active.promptTokens.get(),
                "completionTokens", active.completionTokens.get()), null, now);
        finishTraceRun(runId, active, "COMPLETED", null, null, now);
        runEventHub.publish(runId, "message.done", Map.of("text", text));
        runEventHub.publish(runId, "run.finished", Map.of("runId", runId, "status", "COMPLETED"));
        recordTelemetry("run.completed", Map.of("runId", runId, "promptTokens", active.promptTokens.get(),
                "completionTokens", active.completionTokens.get()));
        activeRuns.remove(runId);
    }

    private void finishFailed(long runId, ActiveRun active, String errorCode, String errorMessage) {
        synchronized (active) {
            if (active.finished) {
                return;
            }
            active.finished = true;
        }
        Instant now = Instant.now();
        String message = errorMessage == null || errorMessage.isBlank() ? "运行失败" : errorMessage;
        String truncated = Texts.truncate(message, 2000);
        runMapper.updateFinished(runId, "FAILED", errorCode, truncated,
                active.promptTokens.get(), active.completionTokens.get(), now);
        finishLlmSpan(runId, active, "FAILED", null, truncated, now);
        finishTraceRun(runId, active, "FAILED", errorCode, truncated, now);
        runEventHub.publish(runId, "error", Map.of("message", truncated));
        runEventHub.publish(runId, "run.finished", Map.of("runId", runId, "status", "FAILED"));
        recordTelemetry("run.failed", Map.of("runId", runId, "errorCode", String.valueOf(errorCode)));
        activeRuns.remove(runId);
    }

    private void finishCancelled(long runId, ActiveRun active) {
        Instant now = Instant.now();
        runMapper.updateFinished(runId, "CANCELLED", "CANCELLED", "用户取消",
                active.promptTokens.get(), active.completionTokens.get(), now);
        finishLlmSpan(runId, active, "CANCELLED", null, "用户取消", now);
        finishTraceRun(runId, active, "CANCELLED", "CANCELLED", "用户取消", now);
        runEventHub.publish(runId, "run.finished", Map.of("runId", runId, "status", "CANCELLED"));
        recordTelemetry("run.cancelled", Map.of("runId", runId));
    }

    private void finishCancelledFromDb(long runId) {
        Instant now = Instant.now();
        runMapper.updateFinished(runId, "CANCELLED", "CANCELLED", "用户取消", null, null, now);
        runEventHub.publish(runId, "run.finished", Map.of("runId", runId, "status", "CANCELLED"));
    }

    private void recordTelemetry(String event, Map<String, Object> attributes) {
        try {
            slotRegistry.get(SlotType.TELEMETRY, TelemetryExporter.class).record(event, attributes);
        } catch (RuntimeException ignored) {
            // 遥测失败不影响主流程
        }
    }

    private void finishLlmSpan(long runId, ActiveRun active, String status, Object response,
            String errorMessage, Instant finishedAt) {
        if (active.llmSpanId == null) {
            return;
        }
        long durationMs = active.llmStartedAt == null ? 0
                : Math.max(0, Duration.between(active.llmStartedAt, finishedAt).toMillis());
        traceRecorder.recordSpan(new TraceRecorder.Span(
                active.workspaceId, runId, active.sessionId, active.traceId,
                active.llmSpanId, null, active.llmSeq, "LLM_CALL", "LLM_CALL", status,
                null, null, active.promptTokens.get(), active.completionTokens.get(),
                active.llmStartedAt, finishedAt, durationMs, errorMessage,
                active.llmRequestJson,
                response == null ? null : Json.stringifyOrFallback(response, "{}"),
                null));
    }

    private void finishTraceRun(long runId, ActiveRun active, String status, String errorCode,
            String errorMessage, Instant finishedAt) {
        if (active.traceId == null) {
            return;
        }
        long durationMs = active.llmStartedAt == null ? 0
                : Math.max(0, Duration.between(active.llmStartedAt, finishedAt).toMillis());
        traceRecorder.recordRun(new TraceRecorder.RunSummary(
                active.workspaceId, runId, active.sessionId, active.traceId, status, null,
                active.promptTokens.get(), active.completionTokens.get(), durationMs,
                errorCode, errorMessage, active.llmStartedAt, finishedAt,
                active.llmStartedAt, finishedAt));
        traceRecorder.recordEvent(new TraceRecorder.Event(
                java.util.UUID.randomUUID().toString(), active.workspaceId, runId, active.traceId,
                active.llmSpanId, active.llmSeq, "run.finished", "Run finished", status,
                Json.stringifyOrFallback(Map.of(
                        "promptTokens", active.promptTokens.get(),
                        "completionTokens", active.completionTokens.get()), "{}"), finishedAt));
        traceRecorder.clearSeq(runId);
    }

    private AgentExecutionPort findExecutionPort(String kind) {
        for (AgentExecutionPort port : executionPorts) {
            if (port.kind() != null && port.kind().equalsIgnoreCase(kind)) {
                return port;
            }
        }
        return null;
    }

    private long sessionIdOf(long runId) {
        return runMapper.findById(runId).map(r -> r.sessionId)
                .orElseThrow(() -> new NotFoundException("Run 不存在"));
    }

    private SessionRow requireOwnedSession(long workspaceId, long userId, long sessionId) {
        return sessionMapper.findOwned(sessionId, workspaceId, userId)
                .orElseThrow(() -> new NotFoundException("会话不存在"));
    }

    private AgentProfileRow resolveAgentProfile(long workspaceId, SessionRow session) {
        AgentProfileRow agent = session.agentProfileId == null ? null
                : agentProfileMapper.findById(session.agentProfileId, workspaceId).orElse(null);
        if (agent != null && (agent.enabled == null || agent.enabled)) {
            return agent;
        }
        return agentProfileMapper.findDefaultByWorkspace(workspaceId).orElse(null);
    }

    /** Agent 绑定的技能组合 + 本次对话临时选择的技能，合并为系统提示词中的技能段。 */
    private String buildSkillPrompt(long workspaceId, AgentProfileRow agentProfile, String requestedSkillKey) {
        List<String> parts = new ArrayList<>();
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        if (agentProfile != null) {
            for (String key : AgentProfileService.parseSkillKeys(agentProfile.skillKeysJson)) {
                appendSkillPrompt(workspaceId, key, false, seen, parts);
            }
        }
        if (requestedSkillKey != null && !requestedSkillKey.isBlank()) {
            appendSkillPrompt(workspaceId, requestedSkillKey.trim(), true, seen, parts);
        }
        return parts.isEmpty() ? null : String.join("\n\n", parts);
    }

    private void appendSkillPrompt(long workspaceId, String key, boolean strict,
            LinkedHashSet<String> seen, List<String> parts) {
        if (key == null || key.isBlank() || !seen.add(key)) {
            return;
        }
        ExtensionManager.PluginSkill pluginSkill = extensionManager.findSkill(key).orElse(null);
        if (pluginSkill != null) {
            parts.add("### 技能：" + pluginSkill.name() + "\n" + pluginSkill.prompt().strip());
            return;
        }
        SkillRow row = skillMapper.findByKey(workspaceId, key)
                .filter(item -> item.enabled == null || item.enabled)
                .orElse(null);
        if (row != null) {
            parts.add("### 技能：" + row.name + "\n" + row.promptMd.strip());
            return;
        }
        if (strict) {
            throw new IllegalArgumentException("未知技能：" + key);
        }
    }

    private RunRow requireOwnedRun(long workspaceId, long userId, long runId) {
        RunRow run = runMapper.findById(runId).orElseThrow(() -> new NotFoundException("Run 不存在"));
        sessionMapper.findOwned(run.sessionId, workspaceId, userId)
                .orElseThrow(() -> new NotFoundException("Run 不存在"));
        return run;
    }

    private static boolean isTerminal(String status) {
        return "COMPLETED".equals(status) || "FAILED".equals(status) || "CANCELLED".equals(status);
    }

    private SessionView toView(SessionRow row) {
        return new SessionView(row.id, row.title, row.createdAt, row.updatedAt, row.agentProfileId,
                row.agentKind == null ? "NATIVE" : row.agentKind, row.externalRuntimeId);
    }

    private RunView toView(RunRow row) {
        return new RunView(row.id, row.sessionId, row.status,
                row.promptTokens == null ? null : row.promptTokens.longValue(),
                row.completionTokens == null ? null : row.completionTokens.longValue(),
                row.errorCode, row.errorMessage, row.startedAt, row.finishedAt);
    }
}
