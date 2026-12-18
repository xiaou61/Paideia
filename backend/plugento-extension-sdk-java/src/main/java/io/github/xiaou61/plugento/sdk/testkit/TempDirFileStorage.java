package io.github.xiaou61.plugento.sdk.testkit;

import io.github.xiaou61.plugento.kernel.api.storage.FileStorage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/** 供测试/扩展作者自测用的本地临时目录 FileStorage，close 时递归清理。 */
public class TempDirFileStorage implements FileStorage, AutoCloseable {

    private final Path root;

    public TempDirFileStorage() {
        try {
            this.root = Files.createTempDirectory("plugento-testkit-");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void put(String key, byte[] content) {
        try {
            Path path = resolve(key);
            Files.createDirectories(path.getParent());
            Files.write(path, content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public byte[] get(String key) {
        try {
            return Files.readAllBytes(resolve(key));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public Path pathOf(String key) {
        return resolve(key);
    }

    private Path resolve(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("文件 key 越出目录：" + key);
        }
        return path;
    }

    @Override
    public void close() {
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // 清理失败不影响测试
                }
            });
        } catch (IOException ignored) {
            // 清理失败不影响测试
        }
    }
}
