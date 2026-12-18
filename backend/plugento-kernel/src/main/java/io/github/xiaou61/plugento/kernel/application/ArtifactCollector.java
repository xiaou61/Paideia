package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.kernel.api.chat.RunStreamEvent;
import io.github.xiaou61.plugento.kernel.api.core.ArtifactRef;
import io.github.xiaou61.plugento.kernel.event.RunEventHub;
import io.github.xiaou61.plugento.kernel.persistence.FileMapper;
import io.github.xiaou61.plugento.kernel.persistence.FileRow;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 校验插件声明的产出文件（不逃逸 artifacts 目录）并登记 files + 推送 artifact.created 事件。 */
@Component
public class ArtifactCollector {

    private final FileMapper fileMapper;
    private final RunEventHub runEventHub;
    private final Path artifactsRoot;

    public ArtifactCollector(FileMapper fileMapper,
            RunEventHub runEventHub,
            @Value("${plugento.files.artifacts-dir:data/artifacts}") String artifactsDir) {
        this.fileMapper = fileMapper;
        this.runEventHub = runEventHub;
        this.artifactsRoot = Path.of(artifactsDir).toAbsolutePath().normalize();
    }

    public Path artifactsRoot() {
        return artifactsRoot;
    }

    public List<ArtifactRef> collect(long workspaceId, long sessionId, long runId, List<ArtifactRef> refs) {
        List<ArtifactRef> out = new ArrayList<>();
        if (refs == null || refs.isEmpty()) {
            return out;
        }
        try {
            Files.createDirectories(artifactsRoot);
        } catch (IOException e) {
            throw new IllegalStateException("无法创建产出目录", e);
        }
        for (ArtifactRef ref : refs) {
            if (ref == null || ref.file() == null || ref.file().isBlank()) {
                continue;
            }
            String relative = ref.file().trim().replace('\\', '/');
            if (relative.startsWith("/") || relative.contains("..")) {
                throw new IllegalArgumentException("产出文件路径非法：" + relative);
            }
            Path resolved = artifactsRoot.resolve(relative).normalize();
            if (!resolved.startsWith(artifactsRoot)) {
                throw new IllegalArgumentException("产出文件越出目录：" + relative);
            }
            if (!Files.isRegularFile(resolved)) {
                throw new IllegalArgumentException("插件声明的产出文件不存在：" + relative);
            }
            try {
                Path runDir = artifactsRoot.resolve("run-" + runId);
                Files.createDirectories(runDir);
                String uniqueName = java.util.UUID.randomUUID().toString().replace("-", "")
                        + "__" + resolved.getFileName();
                Path stored = runDir.resolve(uniqueName).normalize();
                if (!stored.startsWith(artifactsRoot)) {
                    throw new IllegalArgumentException("产出文件存放路径非法：" + relative);
                }
                Files.copy(resolved, stored, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                String storageKey = artifactsRoot.relativize(stored).toString().replace('\\', '/');
                String name = ref.name() == null || ref.name().isBlank()
                        ? resolved.getFileName().toString()
                        : ref.name();
                long size = Files.size(stored);
                FileRow row = new FileRow();
                row.workspaceId = workspaceId;
                row.sessionId = sessionId;
                row.runId = runId;
                row.kind = "ARTIFACT";
                row.name = name;
                row.mimeType = mimeOf(name);
                row.size = size;
                row.sha256 = sha256(Files.readAllBytes(stored));
                row.storageKey = storageKey;
                row.createdAt = Instant.now();
                fileMapper.insert(row);
                Map<String, Object> data = new LinkedHashMap<>();
                data.put("fileId", row.id);
                data.put("name", row.name);
                data.put("mimeType", row.mimeType);
                data.put("size", row.size);
                runEventHub.publish(runId, "artifact.created", data);
                out.add(new ArtifactRef(storageKey, row.name));
            } catch (IOException e) {
                throw new IllegalStateException("读取产出文件失败：" + relative, e);
            }
        }
        return out;
    }

    private static String mimeOf(String name) {
        String lower = name.toLowerCase();
        if (lower.endsWith(".xlsx")) {
            return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        }
        if (lower.endsWith(".csv")) {
            return "text/csv";
        }
        if (lower.endsWith(".pdf")) {
            return "application/pdf";
        }
        return "application/octet-stream";
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
