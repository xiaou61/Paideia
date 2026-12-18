package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.UsageAdminApi;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/usage")
public class UsageAdminController {

    private final UsageAdminApi usageAdminApi;

    public UsageAdminController(UsageAdminApi usageAdminApi) {
        this.usageAdminApi = usageAdminApi;
    }

    @GetMapping
    public PageResult<UsageAdminApi.UsageRecordView> list(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return usageAdminApi.list(user.workspaceId(), new PageQuery(page, size));
    }

    @GetMapping("/summary")
    public UsageAdminApi.UsageSummary summary(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user) {
        return usageAdminApi.summary(user.workspaceId());
    }
}
