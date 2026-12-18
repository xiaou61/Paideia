package io.github.xiaou61.plugento.builtin.files;

import io.github.xiaou61.plugento.kernel.api.storage.FileStorage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** 默认 FileStorage：本地目录实现（可替换为 S3 / OSS 槽位实现）。 */
public class LocalFileStorage implements FileStorage {

    private final Path root;

    public LocalFileStorage(String rootDir) {
        this.root = Path.of(rootDir).toAbsolutePath().normalize();
    }

    @Override
    public void put(String key, byte[] content) {
        Path path = resolve(key);
        try {
            Files.createDirectories(path.getParent());
            Files.write(path, content);
        } catch (IOException e) {
            throw new IllegalStateException("写入文件失败：" + key, e);
        }
    }

    @Override
    public byte[] get(String key) {
        Path path = resolve(key);
        try {
            return Files.readAllBytes(path);
        } catch (IOException e) {
            throw new IllegalStateException("读取文件失败：" + key, e);
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            throw new IllegalStateException("删除文件失败：" + key, e);
        }
    }

    @Override
    public Path pathOf(String key) {
        return resolve(key);
    }

    private Path resolve(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("文件 key 不能为空");
        }
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("文件 key 越出存储目录：" + key);
        }
        return path;
    }
}
