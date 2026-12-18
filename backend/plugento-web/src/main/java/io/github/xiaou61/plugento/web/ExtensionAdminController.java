package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionAdminApi;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionInstallApi;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionView;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/extensions")
public class ExtensionAdminController {

    public record UpdateExtensionRequest(Boolean enabled) {}

    private final ExtensionAdminApi extensionAdminApi;
    private final ExtensionInstallApi extensionInstallApi;

    public ExtensionAdminController(ExtensionAdminApi extensionAdminApi,
            ExtensionInstallApi extensionInstallApi) {
        this.extensionAdminApi = extensionAdminApi;
        this.extensionInstallApi = extensionInstallApi;
    }

    @GetMapping
    public PageResult<ExtensionView> list(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return extensionAdminApi.list(user.workspaceId(), new PageQuery(page, size));
    }

    @AuditAction(action = "extension.update", description = "修改扩展启停状态", targetType = "extension")
    @PatchMapping("/{extensionId}")
    public ExtensionView update(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable String extensionId,
            @RequestBody UpdateExtensionRequest request) {
        if (request == null || request.enabled() == null) {
            throw new IllegalArgumentException("缺少 enabled 字段");
        }
        return extensionAdminApi.setEnabled(user.workspaceId(), extensionId, request.enabled());
    }

    @AuditAction(action = "extension.install", description = "安装扩展插件", targetType = "extension")
    @PostMapping(value = "/install", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ExtensionView install(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestParam("file") MultipartFile file) throws IOException {
        return extensionInstallApi.installZip(user.workspaceId(), file.getOriginalFilename(), file.getBytes());
    }
}
