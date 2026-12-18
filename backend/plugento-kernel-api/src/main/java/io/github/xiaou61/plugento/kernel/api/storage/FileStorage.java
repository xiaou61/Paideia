package io.github.xiaou61.plugento.kernel.api.storage;

import java.nio.file.Path;

/** 文件存储槽位契约：默认本地目录实现，可替换为 S3 / OSS / MinIO。 */
public interface FileStorage {

    void put(String key, byte[] content);

    byte[] get(String key);

    void delete(String key);

    /**
     * 本地实现返回绝对路径，供本地插件进程读取上传文件；
     * 远端对象存储实现可以抛 {@link UnsupportedOperationException}。
     */
    Path pathOf(String key);
}
