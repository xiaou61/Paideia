package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AccountApi;
import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.account.api.UserView;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/members")
public class MemberController {

    public record CreateMemberRequest(String username, String password, String displayName, String role) {}

    private final AccountApi accountApi;

    public MemberController(AccountApi accountApi) {
        this.accountApi = accountApi;
    }

    @GetMapping
    public PageResult<UserView> list(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return accountApi.listMembers(user.workspaceId(), new PageQuery(page, size));
    }

    @AuditAction(action = "member.create", description = "新增成员", targetType = "member")
    @PostMapping
    public UserView create(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestBody CreateMemberRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return accountApi.createMember(user.workspaceId(), request.username(), request.password(),
                request.displayName(), request.role());
    }

    @AuditAction(action = "member.delete", description = "移除成员", targetType = "member")
    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> delete(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long userId) {
        accountApi.deleteMember(user.workspaceId(), userId);
        return ResponseEntity.noContent().build();
    }
}
