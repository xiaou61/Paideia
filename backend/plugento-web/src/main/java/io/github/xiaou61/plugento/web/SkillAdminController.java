package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.SkillAdminApi;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/skills")
public class SkillAdminController {

    private final SkillAdminApi skillAdminApi;

    public SkillAdminController(SkillAdminApi skillAdminApi) {
        this.skillAdminApi = skillAdminApi;
    }

    @GetMapping
    public PageResult<SkillAdminApi.SkillAdminView> list(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return skillAdminApi.list(user.workspaceId(), new PageQuery(page, size));
    }

    @GetMapping("/templates")
    public List<SkillAdminApi.SkillTemplate> templates(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user) {
        return skillAdminApi.templates(user.workspaceId());
    }

    @AuditAction(action = "skill.create", description = "从模板安装技能", targetType = "skill")
    @PostMapping("/templates/{key}/install")
    public SkillAdminApi.SkillAdminView installTemplate(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable String key) {
        return skillAdminApi.installTemplate(user.workspaceId(), key);
    }

    @AuditAction(action = "skill.create", description = "新增技能", targetType = "skill")
    @PostMapping
    public SkillAdminApi.SkillAdminView create(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestBody SkillAdminApi.SkillAdminInput input) {
        return skillAdminApi.create(user.workspaceId(), input);
    }

    @AuditAction(action = "skill.update", description = "修改技能", targetType = "skill")
    @PatchMapping("/{id}")
    public SkillAdminApi.SkillAdminView update(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long id,
            @RequestBody SkillAdminApi.SkillAdminInput input) {
        return skillAdminApi.update(user.workspaceId(), id, input);
    }

    @AuditAction(action = "skill.delete", description = "删除技能", targetType = "skill")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long id) {
        skillAdminApi.delete(user.workspaceId(), id);
        return ResponseEntity.noContent().build();
    }
}
