package io.github.xiaou61.plugento.kernel.api.files;

/** 上传文件与运行产出物的读写端口。 */
public interface FileApi {

    FileView upload(long workspaceId, String fileName, String mimeType, byte[] content);

    StoredFile download(long workspaceId, long fileId);
}
