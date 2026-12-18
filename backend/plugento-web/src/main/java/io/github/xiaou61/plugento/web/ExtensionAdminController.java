package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionAdminApi;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionInstallApi;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionView;
import java.io.IOException;
import java.util.List;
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
    public List<ExtensionView> list(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user) {
        return extensionAdminApi.list(user.workspaceId());
    }

    @PatchMapping("/{extensionId}")
    public ExtensionView update(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable String extensionId,
            @RequestBody UpdateExtensionRequest request) {
        if (request == null || request.enabled() == null) {
            throw new IllegalArgumentException("缺少 enabled 字段");
        }
        return extensionAdminApi.setEnabled(user.workspaceId(), extensionId, request.enabled());
    }

    @PostMapping(value = "/install", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ExtensionView install(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestParam("file") MultipartFile file) throws IOException {
        return extensionInstallApi.installZip(user.workspaceId(), file.getOriginalFilename(), file.getBytes());
    }
}
