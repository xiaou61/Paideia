package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import io.github.xiaou61.plugento.kernel.api.files.FileApi;
import io.github.xiaou61.plugento.kernel.api.files.FileView;
import io.github.xiaou61.plugento.kernel.api.files.StoredFile;
import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import io.github.xiaou61.plugento.kernel.api.storage.FileStorage;
import io.github.xiaou61.plugento.kernel.persistence.FileMapper;
import io.github.xiaou61.plugento.kernel.persistence.FileRow;
import io.github.xiaou61.plugento.kernel.slot.SlotRegistry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** 上传文件与产出文件的元数据、鉴权与读写。 */
@Service
public class FileService implements FileApi {

    private static final long MAX_SIZE = 20L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "xlsx", "xlsm", "csv", "pdf", "txt", "png", "jpg", "jpeg");

    private final SlotRegistry slotRegistry;
    private final FileMapper fileMapper;
    private final Path artifactsRoot;

    public FileService(SlotRegistry slotRegistry,
            FileMapper fileMapper,
            @Value("${plugento.files.artifacts-dir:data/artifacts}") String artifactsDir) {
        this.slotRegistry = slotRegistry;
        this.fileMapper = fileMapper;
        this.artifactsRoot = Path.of(artifactsDir).toAbsolutePath().normalize();
    }

    @Override
    public FileView upload(long workspaceId, String fileName, String mimeType, byte[] content) {
        if (content == null) {
            throw new IllegalArgumentException("文件内容为空");
        }
        if (content.length > MAX_SIZE) {
            throw new IllegalArgumentException("文件超过 20MB 上限");
        }
        String safeName = fileName == null ? "" : Path.of(fileName).getFileName().toString();
        if (safeName.isBlank() || safeName.length() > 255) {
            throw new IllegalArgumentException("文件名不合法");
        }
        String ext = extensionOf(safeName);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new IllegalArgumentException("不支持的文件类型：" + ext);
        }
        String storageKey = "upload/" + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        FileStorage storage = slotRegistry.get(SlotType.FILE_STORAGE, FileStorage.class);
        storage.put(storageKey, content);

        FileRow row = new FileRow();
        row.workspaceId = workspaceId;
        row.kind = "UPLOAD";
        row.name = safeName;
        row.mimeType = mimeType == null || mimeType.isBlank() ? "application/octet-stream" : mimeType;
        row.size = (long) content.length;
        row.sha256 = sha256(content);
        row.storageKey = storageKey;
        row.createdAt = Instant.now();
        fileMapper.insert(row);
        return new FileView(row.id, row.name, row.mimeType, row.size);
    }

    @Override
    public StoredFile download(long workspaceId, long fileId) {
        FileRow row = fileMapper.findByIdAndWorkspace(fileId, workspaceId)
                .orElseThrow(() -> new NotFoundException("文件不存在"));
        try {
            byte[] content;
            if ("ARTIFACT".equals(row.kind)) {
                Path resolved = artifactsRoot.resolve(row.storageKey).normalize();
                if (!resolved.startsWith(artifactsRoot) || !Files.isRegularFile(resolved)) {
                    throw new NotFoundException("文件不存在");
                }
                content = Files.readAllBytes(resolved);
            } else {
                content = slotRegistry.get(SlotType.FILE_STORAGE, FileStorage.class).get(row.storageKey);
            }
            return new StoredFile(new FileView(row.id, row.name, row.mimeType, row.size), content);
        } catch (IOException e) {
            throw new NotFoundException("文件不存在");
        }
    }

    private static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
