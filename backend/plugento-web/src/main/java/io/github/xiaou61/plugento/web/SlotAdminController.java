package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.SlotAdminApi;
import io.github.xiaou61.plugento.kernel.api.admin.SlotView;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/slots")
public class SlotAdminController {

    public record BindRequest(String extensionId) {}

    private final SlotAdminApi slotAdminApi;

    public SlotAdminController(SlotAdminApi slotAdminApi) {
        this.slotAdminApi = slotAdminApi;
    }

    @GetMapping
    public List<SlotView> list() {
        return slotAdminApi.list();
    }

    @AuditAction(action = "slot.bind", description = "切换槽位绑定", targetType = "slot")
    @PutMapping("/{slot}/binding")
    public List<SlotView> bind(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable String slot,
            @RequestBody BindRequest request) {
        if (request == null || request.extensionId() == null || request.extensionId().isBlank()) {
            throw new IllegalArgumentException("缺少 extensionId");
        }
        slotAdminApi.bind(user.workspaceId(), slot, request.extensionId());
        return slotAdminApi.list();
    }
}
