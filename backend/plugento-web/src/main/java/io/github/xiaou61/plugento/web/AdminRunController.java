package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.RunAdminApi;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/runs")
public class AdminRunController {

    private final RunAdminApi runAdminApi;

    public AdminRunController(RunAdminApi runAdminApi) {
        this.runAdminApi = runAdminApi;
    }

    @GetMapping
    public List<RunAdminApi.RunAdminView> list(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long sessionId) {
        return runAdminApi.list(user.workspaceId(), status, sessionId);
    }
}
