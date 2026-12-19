package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.RunAdminApi;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
    public PageResult<RunAdminApi.RunAdminView> list(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long sessionId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return runAdminApi.list(user.workspaceId(), status, sessionId, new PageQuery(page, size));
    }

    @GetMapping("/{runId}/steps")
    public java.util.List<RunAdminApi.RunStepView> steps(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long runId) {
        return runAdminApi.steps(user.workspaceId(), runId);
    }

    @GetMapping("/{runId}/trace")
    public RunAdminApi.RunTraceView trace(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long runId) {
        return runAdminApi.trace(user.workspaceId(), runId);
    }
}
