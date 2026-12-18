package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.files.FileApi;
import io.github.xiaou61.plugento.kernel.api.files.FileView;
import io.github.xiaou61.plugento.kernel.api.files.StoredFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/files")
public class FileController {

    private final FileApi fileApi;

    public FileController(FileApi fileApi) {
        this.fileApi = fileApi;
    }

    @AuditAction(action = "file.upload", description = "上传文件", targetType = "file")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public FileView upload(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestParam("file") MultipartFile file) throws IOException {
        return fileApi.upload(user.workspaceId(), file.getOriginalFilename(),
                file.getContentType(), file.getBytes());
    }

    @GetMapping("/{fileId}/content")
    public ResponseEntity<byte[]> download(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long fileId) {
        StoredFile stored = fileApi.download(user.workspaceId(), fileId);
        MediaType mediaType;
        try {
            mediaType = stored.file().mimeType() == null
                    ? MediaType.APPLICATION_OCTET_STREAM
                    : MediaType.parseMediaType(stored.file().mimeType());
        } catch (RuntimeException e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(stored.file().name(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(stored.content());
    }
}
