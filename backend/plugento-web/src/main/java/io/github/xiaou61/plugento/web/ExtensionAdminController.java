package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionAdminApi;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionInstallApi;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionVersionView;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionView;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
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

    public record SaveConfigRequest(Map<String, String> values) {}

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

    @GetMapping("/{extensionId}/config")
    public ExtensionAdminApi.ExtensionConfigView config(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable String extensionId) {
        return extensionAdminApi.getConfig(user.workspaceId(), extensionId);
    }

    @AuditAction(action = "extension.config.update", description = "更新扩展配置", targetType = "extension")
    @PutMapping("/{extensionId}/config")
    public ExtensionAdminApi.ExtensionConfigView saveConfig(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable String extensionId,
            @RequestBody SaveConfigRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        extensionAdminApi.saveConfig(user.workspaceId(), extensionId, request.values());
        return extensionAdminApi.getConfig(user.workspaceId(), extensionId);
    }

    @GetMapping("/{extensionId}/logs")
    public ExtensionAdminApi.ExtensionLogView logs(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable String extensionId,
            @RequestParam(defaultValue = "200") int tail) {
        return extensionAdminApi.logs(user.workspaceId(), extensionId, tail);
    }

    @GetMapping("/{extensionId}/health")
    public ExtensionAdminApi.ExtensionLogView health(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable String extensionId) {
        return extensionAdminApi.logs(user.workspaceId(), extensionId, 50);
    }

    @GetMapping("/{extensionId}/versions")
    public List<ExtensionVersionView> versions(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable String extensionId) {
        return extensionInstallApi.listVersions(user.workspaceId(), extensionId);
    }

    @AuditAction(action = "extension.rollback", description = "回滚扩展版本", targetType = "extension")
    @PostMapping("/{extensionId}/versions/{version}/rollback")
    public ExtensionView rollback(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable String extensionId,
            @PathVariable String version) {
        return extensionInstallApi.rollback(user.workspaceId(), extensionId, version);
    }
}
