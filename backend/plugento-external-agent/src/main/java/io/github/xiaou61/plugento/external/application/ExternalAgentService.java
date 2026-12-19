package io.github.xiaou61.plugento.external.application;

import io.github.xiaou61.plugento.common.util.AuditChanges;
import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.common.util.Texts;
import io.github.xiaou61.plugento.external.acp.AcpExternalClient;
import io.github.xiaou61.plugento.external.config.ExternalAgentProperties;
import io.github.xiaou61.plugento.external.persistence.ExternalAgentMapper;
import io.github.xiaou61.plugento.external.persistence.ExternalAgentRow;
import io.github.xiaou61.plugento.external.sandbox.SandboxLauncher;
import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import io.github.xiaou61.plugento.kernel.api.external.ExternalAgentAdminApi;
import io.github.xiaou61.plugento.kernel.api.execution.AgentExecutionPort;
import io.github.xiaou61.plugento.kernel.api.execution.AgentExecutionRequest;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEvent;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessEventSink;
import io.github.xiaou61.plugento.kernel.api.harness.HarnessRun;
import io.github.xiaou61.plugento.kernel.api.security.SecretCipher;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 外部 Agent 连接器服务：管理端 CRUD/模板 + 工作台列表 + ACP 运行与沙箱调度。 */
@Service
@ConditionalOnProperty(prefix = "plugento.external-agents", name = "enabled", havingValue = "true")
public class ExternalAgentService implements ExternalAgentAdminApi, AgentExecutionPort {

    private static final Logger log = LoggerFactory.getLogger(ExternalAgentService.class);
    private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]*$");
    private static final List<String> SANDBOX_MODES = List.of("LOCAL", "DOCKER");
    private static final List<String> PERMISSION_MODES = List.of("READ_ONLY", "WORKSPACE_WRITE", "FULL_AUTO");
    private static final ScheduledExecutorService TIMEOUTS = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "external-agent-timeouts");
        thread.setDaemon(true);
        return thread;
    });

    private record TemplateDef(String key, String name, String icon, String category, String description,
            List<String> command) {}

    private static final String BUILTIN_PERMISSION_MODE = "FULL_AUTO";
    private static final List<TemplateDef> TEMPLATE_DEFS = List.of(
            new TemplateDef("claude-code", "Claude Code", "✳️", "编程",
                    "Claude Code 运行底座（Docker 镜像内置 OpenClaude + ACP 适配器，需配置 OPENAI_* 环境变量）",
                    List.of("plugento-claude-acp.sh")),
            new TemplateDef("codex", "Codex", "⌨️", "编程",
                    "Codex 运行底座（Docker 镜像内置 codex-acp，需配置 OPENAI_* 环境变量）",
                    List.of("plugento-codex-acp.sh")),
            new TemplateDef("pi", "Pi", "🥧", "编程",
                    "Pi 运行底座（Docker 镜像内置 pi-acp，需配置 OPENAI_* 环境变量）",
                    List.of("plugento-pi-acp.sh")));

    private final ExternalAgentMapper mapper;
    private final SecretCipher secretCipher;
    private final ExternalAgentProperties properties;
    private final SandboxLauncher sandboxLauncher;

    public ExternalAgentService(ExternalAgentMapper mapper, SecretCipher secretCipher,
            ExternalAgentProperties properties, SandboxLauncher sandboxLauncher) {
        this.mapper = mapper;
        this.secretCipher = secretCipher;
        this.properties = properties;
        this.sandboxLauncher = sandboxLauncher;
    }

    // ---------- ExternalAgentAdminApi ----------

    @Override
    public Status status() {
        return new Status(true, SANDBOX_MODES, PERMISSION_MODES,
                properties.defaultSandboxMode(), properties.dockerNetwork());
    }

    @Override
    public List<Template> templates() {
        return TEMPLATE_DEFS.stream().map(def -> new Template(def.key(), def.name(), def.icon(), def.category(),
                def.description(), "ACP", def.command(), properties.defaultSandboxMode(),
                properties.defaultDockerImage(), BUILTIN_PERMISSION_MODE, Map.of())).toList();
    }

    @Override
    public View installTemplate(long workspaceId, String templateKey) {
        TemplateDef def = TEMPLATE_DEFS.stream().filter(item -> item.key().equals(templateKey)).findFirst()
                .orElseThrow(() -> new NotFoundException("外部 Agent 模板不存在：" + templateKey));
        if (mapper.findByRuntimeKey(workspaceId, def.key()).isPresent()) {
            throw new IllegalArgumentException("连接器已存在：" + def.key());
        }
        Instant now = Instant.now();
        ExternalAgentRow row = new ExternalAgentRow();
        row.workspaceId = workspaceId;
        row.runtimeKey = def.key();
        row.name = def.name();
        row.icon = def.icon();
        row.category = def.category();
        row.description = def.description();
        row.protocol = "ACP";
        row.commandJson = Json.stringify(def.command());
        row.envJson = "{}";
        row.secretEnvEnc = null;
        row.sandboxMode = properties.defaultSandboxMode();
        row.sandboxImage = properties.defaultDockerImage();
        row.permissionMode = BUILTIN_PERMISSION_MODE;
        row.enabled = false;
        row.createdAt = now;
        row.updatedAt = now;
        mapper.insert(row);
        AuditChanges.record(null, snapshot(row));
        return view(row);
    }

    @Override
    public PageResult<View> list(long workspaceId, PageQuery query) {
        ensureBuiltinBases(workspaceId);
        long total = mapper.countByWorkspace(workspaceId);
        List<View> items = mapper.listPageByWorkspace(workspaceId, query.size(), query.offset()).stream()
                .map(this::view).toList();
        return PageResult.of(items, total, query);
    }

    @Override
    public View create(long workspaceId, Input input) {
        if (input == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        String key = validateKey(input.runtimeKey());
        if (mapper.findByRuntimeKey(workspaceId, key).isPresent()) {
            throw new IllegalArgumentException("连接器 Key 已存在：" + key);
        }
        Instant now = Instant.now();
        ExternalAgentRow row = new ExternalAgentRow();
        row.workspaceId = workspaceId;
        row.runtimeKey = key;
        row.name = requireName(input.name());
        row.icon = normalizeIcon(input.icon());
        row.category = normalizeText(input.category(), "编程");
        row.description = normalizeNullable(input.description());
        row.protocol = normalizeProtocol(input.protocol());
        row.commandJson = Json.stringify(requireCommand(input.command()));
        Map<String, String> env = cleanMap(input.env());
        row.envJson = Json.stringify(env);
        Map<String, String> secrets = cleanMap(input.secretEnv());
        row.secretEnvEnc = secrets.isEmpty() ? null : secretCipher.encrypt(Json.stringify(secrets));
        row.sandboxMode = normalizeSandboxMode(input.sandboxMode());
        row.sandboxImage = normalizeNullable(input.sandboxImage());
        row.permissionMode = normalizePermissionMode(input.permissionMode());
        row.enabled = Boolean.TRUE.equals(input.enabled());
        validateSandbox(row);
        row.createdAt = now;
        row.updatedAt = now;
        mapper.insert(row);
        AuditChanges.record(null, snapshot(row));
        return view(row);
    }

    @Override
    public View update(long workspaceId, long id, Input input) {
        ExternalAgentRow row = mapper.findById(id, workspaceId)
                .orElseThrow(() -> new NotFoundException("外部 Agent 不存在"));
        Map<String, Object> before = snapshot(row);
        if (input == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        if (input.runtimeKey() != null && !input.runtimeKey().isBlank() && !input.runtimeKey().trim().equals(row.runtimeKey)) {
            String key = validateKey(input.runtimeKey());
            if (mapper.findByRuntimeKey(workspaceId, key).isPresent()) {
                throw new IllegalArgumentException("连接器 Key 已存在：" + key);
            }
            row.runtimeKey = key;
        }
        if (input.name() != null) {
            row.name = requireName(input.name());
        }
        if (input.icon() != null) {
            row.icon = normalizeIcon(input.icon());
        }
        if (input.category() != null) {
            row.category = normalizeText(input.category(), "编程");
        }
        if (input.description() != null) {
            row.description = normalizeNullable(input.description());
        }
        if (input.protocol() != null && !input.protocol().isBlank()) {
            row.protocol = normalizeProtocol(input.protocol());
        }
        if (input.command() != null && !input.command().isEmpty()) {
            row.commandJson = Json.stringify(requireCommand(input.command()));
        }
        if (input.env() != null) {
            row.envJson = Json.stringify(cleanMap(input.env()));
        }
        if (input.secretEnv() != null) {
            Map<String, String> existing = decryptSecretEnv(row.secretEnvEnc);
            for (Map.Entry<String, String> entry : input.secretEnv().entrySet()) {
                String name = entry.getKey() == null ? "" : entry.getKey().trim();
                String value = entry.getValue();
                if (!name.isEmpty() && value != null && !value.isBlank()) {
                    existing.put(name, value);
                }
            }
            row.secretEnvEnc = existing.isEmpty() ? null : secretCipher.encrypt(Json.stringify(existing));
        }
        if (input.sandboxMode() != null && !input.sandboxMode().isBlank()) {
            row.sandboxMode = normalizeSandboxMode(input.sandboxMode());
        }
        if (input.sandboxImage() != null) {
            row.sandboxImage = normalizeNullable(input.sandboxImage());
        }
        if (input.permissionMode() != null && !input.permissionMode().isBlank()) {
            row.permissionMode = normalizePermissionMode(input.permissionMode());
        }
        if (input.enabled() != null) {
            row.enabled = input.enabled();
        }
        validateSandbox(row);
        row.updatedAt = Instant.now();
        mapper.update(row);
        AuditChanges.record(before, snapshot(row));
        return view(row);
    }

    @Override
    public void delete(long workspaceId, long id) {
        ExternalAgentRow row = mapper.findById(id, workspaceId)
                .orElseThrow(() -> new NotFoundException("外部 Agent 不存在"));
        AuditChanges.record(snapshot(row), null);
        mapper.delete(id, workspaceId);
    }

    // ---------- AgentExecutionPort ----------

    @Override
    public boolean supports(String kind) {
        return kind != null && !kind.isBlank() && !"NATIVE".equalsIgnoreCase(kind.trim());
    }

    @Override
    public boolean isAvailable(long workspaceId, String kind) {
        String key = normalizeKind(kind);
        if (key.isEmpty()) {
            return false;
        }
        ensureBuiltinBases(workspaceId);
        return mapper.findByRuntimeKey(workspaceId, key)
                .map(row -> Boolean.TRUE.equals(row.enabled))
                .orElse(false);
    }

    @Override
    public HarnessRun start(AgentExecutionRequest request, HarnessEventSink sink) {
        String key = normalizeKind(request.kind());
        ensureBuiltinBases(request.workspaceId());
        ExternalAgentRow row = mapper.findByRuntimeKey(request.workspaceId(), key)
                .filter(item -> Boolean.TRUE.equals(item.enabled))
                .orElseThrow(() -> new IllegalArgumentException("运行底座不存在或未启用：" + request.kind()));
        Path workspace = sandboxLauncher.workspaceDir(request.workspaceId(), request.sessionId());
        List<String> attachmentNames = new ArrayList<>();
        for (AgentExecutionRequest.Attachment attachment : request.attachments()) {
            copyAttachment(workspace, attachment);
            attachmentNames.add(attachment.name());
        }
        Map<String, String> env = new LinkedHashMap<>(parseMap(row.envJson));
        env.putAll(decryptSecretEnv(row.secretEnvEnc));
        List<String> command = parseList(row.commandJson);
        SandboxLauncher.Launched launched = sandboxLauncher.launch(row, command, workspace, request.runId(), env);
        AtomicBoolean cancelled = new AtomicBoolean(false);
        AtomicBoolean timedOut = new AtomicBoolean(false);
        StringBuilder stderrTail = new StringBuilder();
        startStderrReader(launched.process(), request.runId(), stderrTail);
        String prompt = AcpExternalClient.buildPrompt(request.history(), attachmentNames);
        ScheduledFuture<?> timeout = TIMEOUTS.schedule(() -> {
            timedOut.set(true);
            launched.destroy();
        }, properties.runTimeoutSeconds(), TimeUnit.SECONDS);
        Thread.ofVirtual().name("external-acp-" + request.runId()).start(() -> {
            try {
                AcpExternalClient client = new AcpExternalClient(
                        launched.process().getInputStream(), launched.process().getOutputStream(),
                        launched.agentCwd(), row.permissionMode, prompt, sink, cancelled, timedOut);
                client.runTurn();
            } catch (RuntimeException e) {
                if (!cancelled.get()) {
                    String message = e.getMessage() == null || e.getMessage().isBlank()
                            ? "外部 Agent 运行失败" : e.getMessage();
                    String tail = tailOf(stderrTail);
                    if (!tail.isBlank()) {
                        message = message + "：" + tail;
                    }
                    sink.emit(new HarnessEvent.RunFailed(Texts.truncate(message, 2000)));
                }
            } finally {
                timeout.cancel(false);
                launched.destroy();
            }
        });
        return new HarnessRun() {
            @Override
            public void resume(boolean approved) {
                // 外部 Agent 的权限由连接器权限档与沙箱决定，不走内核工具确认
            }

            @Override
            public void cancel() {
                cancelled.set(true);
                launched.destroy();
            }
        };
    }

    // ---------- internals ----------

    private void startStderrReader(Process process, long runId, StringBuilder stderrTail) {
        Thread.ofVirtual().name("external-stderr-" + runId).start(() -> {
            try (BufferedReader err = new BufferedReader(
                    new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = err.readLine()) != null) {
                    log.debug("[external:{}] {}", runId, line);
                    synchronized (stderrTail) {
                        stderrTail.append(line).append('\n');
                        if (stderrTail.length() > 4000) {
                            stderrTail.delete(0, stderrTail.length() - 4000);
                        }
                    }
                }
            } catch (IOException ignored) {
                // 进程结束
            }
        });
    }

    private static String tailOf(StringBuilder stderrTail) {
        synchronized (stderrTail) {
            String text = stderrTail.toString().strip();
            return text.length() <= 500 ? text : text.substring(text.length() - 500);
        }
    }

    private static void copyAttachment(Path workspace, AgentExecutionRequest.Attachment attachment) {
        if (attachment == null || attachment.path() == null || attachment.path().isBlank()) {
            return;
        }
        try {
            Path source = Path.of(attachment.path()).toAbsolutePath().normalize();
            if (!Files.isRegularFile(source)) {
                return;
            }
            String name = attachment.name() == null ? "" : attachment.name().trim();
            if (name.isEmpty()) {
                name = source.getFileName().toString();
            }
            String fileName = Path.of(name).getFileName().toString();
            Path target = workspace.resolve(fileName).normalize();
            if (!fileName.isEmpty() && target.startsWith(workspace)) {
                Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (RuntimeException | IOException e) {
            log.warn("复制外部 Agent 附件失败：{}", e.getMessage());
        }
    }

    private View view(ExternalAgentRow row) {
        return new View(row.id, row.runtimeKey, row.name, normalizeIcon(row.icon),
                normalizeText(row.category, "编程"), row.description == null ? "" : row.description,
                row.protocol, parseList(row.commandJson), row.sandboxMode, row.sandboxImage,
                row.permissionMode, parseMap(row.envJson), new ArrayList<>(decryptSecretEnv(row.secretEnvEnc).keySet()),
                Boolean.TRUE.equals(row.enabled), row.createdAt, row.updatedAt);
    }

    private Map<String, Object> snapshot(ExternalAgentRow row) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", row.id);
        map.put("runtimeKey", row.runtimeKey);
        map.put("name", row.name);
        map.put("icon", row.icon);
        map.put("category", row.category);
        map.put("description", row.description);
        map.put("protocol", row.protocol);
        map.put("command", parseList(row.commandJson));
        map.put("sandboxMode", row.sandboxMode);
        map.put("sandboxImage", row.sandboxImage);
        map.put("permissionMode", row.permissionMode);
        map.put("env", parseMap(row.envJson));
        map.put("secretKeys", new ArrayList<>(decryptSecretEnv(row.secretEnvEnc).keySet()));
        map.put("enabled", Boolean.TRUE.equals(row.enabled));
        return map;
    }

    private static String normalizeKind(String kind) {
        return kind == null ? "" : kind.trim().toLowerCase(Locale.ROOT);
    }

    /** 首次访问时为工作区补齐内置运行底座（claude-code / codex / pi），默认启用并使用 Docker 沙箱。 */
    private void ensureBuiltinBases(long workspaceId) {
        for (TemplateDef def : TEMPLATE_DEFS) {
            if (mapper.findByRuntimeKey(workspaceId, def.key()).isPresent()) {
                continue;
            }
            Instant now = Instant.now();
            ExternalAgentRow row = new ExternalAgentRow();
            row.workspaceId = workspaceId;
            row.runtimeKey = def.key();
            row.name = def.name();
            row.icon = def.icon();
            row.category = def.category();
            row.description = def.description();
            row.protocol = "ACP";
            row.commandJson = Json.stringify(def.command());
            row.envJson = "{}";
            row.secretEnvEnc = null;
            row.sandboxMode = properties.defaultSandboxMode();
            row.sandboxImage = properties.defaultDockerImage();
            row.permissionMode = BUILTIN_PERMISSION_MODE;
            row.enabled = true;
            row.createdAt = now;
            row.updatedAt = now;
            try {
                mapper.insert(row);
            } catch (org.springframework.dao.DuplicateKeyException ignored) {
                // 并发初始化时另一个请求已插入
            }
        }
    }

    private static String validateKey(String raw) {
        String key = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (!KEY_PATTERN.matcher(key).matches()) {
            throw new IllegalArgumentException("连接器 Key 只能包含小写字母、数字与连字符，且以字母或数字开头");
        }
        return key;
    }

    private static String requireName(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("名称不能为空");
        }
        return name.length() > 120 ? name.substring(0, 120) : name;
    }

    private static String normalizeIcon(String raw) {
        return raw == null || raw.isBlank() ? "🤖" : raw.trim();
    }

    private static String normalizeText(String raw, String fallback) {
        return raw == null || raw.isBlank() ? fallback : raw.trim();
    }

    private static String normalizeNullable(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        return value.isEmpty() ? null : value;
    }

    private static String normalizeProtocol(String raw) {
        String protocol = raw == null || raw.isBlank() ? "ACP" : raw.trim().toUpperCase(Locale.ROOT);
        if (!"ACP".equals(protocol)) {
            throw new IllegalArgumentException("暂只支持 ACP 协议");
        }
        return protocol;
    }

    private List<String> requireCommand(List<String> command) {
        List<String> cleaned = new ArrayList<>();
        if (command != null) {
            for (String token : command) {
                if (token != null && !token.isBlank()) {
                    cleaned.add(token.trim());
                }
            }
        }
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("启动命令不能为空");
        }
        return cleaned;
    }

    private static Map<String, String> cleanMap(Map<String, String> input) {
        Map<String, String> cleaned = new LinkedHashMap<>();
        if (input != null) {
            for (Map.Entry<String, String> entry : input.entrySet()) {
                String key = entry.getKey() == null ? "" : entry.getKey().trim();
                if (!key.isEmpty() && entry.getValue() != null && !entry.getValue().isBlank()) {
                    cleaned.put(key, entry.getValue());
                }
            }
        }
        return cleaned;
    }

    private String normalizeSandboxMode(String raw) {
        String mode = raw == null || raw.isBlank() ? properties.defaultSandboxMode() : raw.trim().toUpperCase(Locale.ROOT);
        if (!SANDBOX_MODES.contains(mode)) {
            throw new IllegalArgumentException("沙箱模式只支持 LOCAL 或 DOCKER");
        }
        return mode;
    }

    private static String normalizePermissionMode(String raw) {
        String mode = raw == null || raw.isBlank() ? "WORKSPACE_WRITE" : raw.trim().toUpperCase(Locale.ROOT);
        if (!PERMISSION_MODES.contains(mode)) {
            throw new IllegalArgumentException("权限档只支持 READ_ONLY / WORKSPACE_WRITE / FULL_AUTO");
        }
        return mode;
    }

    private static void validateSandbox(ExternalAgentRow row) {
        if ("DOCKER".equals(row.sandboxMode) && Boolean.TRUE.equals(row.enabled)
                && (row.sandboxImage == null || row.sandboxImage.isBlank())) {
            throw new IllegalArgumentException("启用 DOCKER 沙箱前需要填写沙箱镜像");
        }
    }

    private static List<String> parseList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            var node = Json.mapper().readTree(json);
            if (node == null || !node.isArray()) {
                return List.of();
            }
            List<String> out = new ArrayList<>();
            for (var item : node) {
                String value = item.asText();
                if (value != null && !value.isBlank()) {
                    out.add(value);
                }
            }
            return out;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> parseMap(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            Object raw = Json.mapper().readValue(json, Object.class);
            if (!(raw instanceof Map<?, ?> map)) {
                return new LinkedHashMap<>();
            }
            Map<String, String> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    out.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
                }
            }
            return out;
        } catch (RuntimeException e) {
            return new LinkedHashMap<>();
        }
    }

    private Map<String, String> decryptSecretEnv(String encrypted) {
        if (encrypted == null || encrypted.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return parseMap(secretCipher.decrypt(encrypted));
        } catch (RuntimeException e) {
            log.warn("解密外部 Agent 密钥配置失败：{}", e.getMessage());
            return new LinkedHashMap<>();
        }
    }
}
