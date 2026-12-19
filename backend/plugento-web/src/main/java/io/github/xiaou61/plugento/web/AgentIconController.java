package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.common.util.AuditChanges;
import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Agent 图标上传与公开读取：上传走管理端鉴权路径，图标文件使用随机文件名公开缓存读取。 */
@RestController
public class AgentIconController {

    private static final long MAX_ICON_BYTES = 1024L * 1024;
    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/png", "png",
            "image/jpeg", "jpg",
            "image/jpg", "jpg",
            "image/webp", "webp",
            "image/gif", "gif");
    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "png", "image/png",
            "jpg", "image/jpeg",
            "webp", "image/webp",
            "gif", "image/gif");

    private final Path iconDir;

    public AgentIconController(@Value("${plugento.files.dir:data/files}") String filesDir) {
        this.iconDir = Path.of(filesDir).toAbsolutePath().normalize().resolve("agent-icons");
    }

    public record IconUploadResult(String url) {}

    @AuditAction(action = "agent.icon.upload", description = "上传 Agent 图标", targetType = "agent")
    @PostMapping(value = "/api/v1/agent-profiles/icon", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public IconUploadResult upload(@RequestParam("file") MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("图标文件为空");
        }
        if (file.getSize() > MAX_ICON_BYTES) {
            throw new IllegalArgumentException("图标不能超过 1MB");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        String ext = EXTENSIONS.get(contentType);
        if (ext == null) {
            throw new IllegalArgumentException("只支持 PNG / JPG / WebP / GIF 图片");
        }
        byte[] bytes = file.getBytes();
        if (!looksLikeImage(bytes, ext)) {
            throw new IllegalArgumentException("图标文件内容与图片格式不符");
        }
        Files.createDirectories(iconDir);
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path target = iconDir.resolve(fileName).normalize();
        if (!target.startsWith(iconDir)) {
            throw new IllegalArgumentException("非法图标路径");
        }
        Files.write(target, bytes);
        String url = "/api/v1/agent-icons/" + fileName;
        AuditChanges.record("icon", null, java.util.Map.of("url", url));
        return new IconUploadResult(url);
    }

    @GetMapping("/api/v1/agent-icons/{fileName}")
    public ResponseEntity<byte[]> serve(@PathVariable String fileName) throws IOException {
        if (fileName == null || !fileName.matches("[a-f0-9]{32}\\.(png|jpg|webp|gif)")) {
            throw new NotFoundException("图标不存在");
        }
        Path file = iconDir.resolve(fileName).normalize();
        if (!file.startsWith(iconDir) || !Files.isRegularFile(file)) {
            throw new NotFoundException("图标不存在");
        }
        String ext = fileName.substring(fileName.lastIndexOf('.') + 1);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(CONTENT_TYPES.get(ext)))
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(365)).cachePublic())
                .header("X-Content-Type-Options", "nosniff")
                .body(Files.readAllBytes(file));
    }

    private static boolean looksLikeImage(byte[] bytes, String ext) {
        if (bytes == null || bytes.length < 12) {
            return false;
        }
        return switch (ext) {
            case "png" -> (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                    && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A;
            case "jpg" -> (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
            case "gif" -> startsWithAscii(bytes, "GIF87a") || startsWithAscii(bytes, "GIF89a");
            case "webp" -> startsWithAscii(bytes, "RIFF") && asciiAt(bytes, 8, "WEBP");
            default -> false;
        };
    }

    private static boolean startsWithAscii(byte[] bytes, String prefix) {
        return asciiAt(bytes, 0, prefix);
    }

    private static boolean asciiAt(byte[] bytes, int offset, String text) {
        byte[] expected = text.getBytes(StandardCharsets.US_ASCII);
        if (bytes.length < offset + expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (bytes[offset + i] != expected[i]) {
                return false;
            }
        }
        return true;
    }
}
