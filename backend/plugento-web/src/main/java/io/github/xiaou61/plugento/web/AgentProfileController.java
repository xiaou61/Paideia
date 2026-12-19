package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.AgentProfileApi;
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
@RequestMapping("/api/v1/agent-profiles")
public class AgentProfileController {

    private final AgentProfileApi agentProfileApi;

    public AgentProfileController(AgentProfileApi agentProfileApi) {
        this.agentProfileApi = agentProfileApi;
    }

    @GetMapping
    public PageResult<AgentProfileApi.AgentProfileView> list(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return agentProfileApi.list(user.workspaceId(), new PageQuery(page, size));
    }

    @GetMapping("/templates")
    public List<AgentProfileApi.AgentTemplate> templates() {
        return agentProfileApi.templates();
    }

    @AuditAction(action = "agent.create", description = "从模板安装 Agent", targetType = "agent")
    @PostMapping("/templates/{templateKey}/install")
    public AgentProfileApi.AgentProfileView installTemplate(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable String templateKey) {
        return agentProfileApi.installTemplate(user.workspaceId(), templateKey);
    }

    @AuditAction(action = "agent.create", description = "新增 Agent", targetType = "agent")
    @PostMapping
    public AgentProfileApi.AgentProfileView create(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestBody AgentProfileApi.AgentProfileInput input) {
        return agentProfileApi.create(user.workspaceId(), input);
    }

    @AuditAction(action = "agent.update", description = "修改 Agent", targetType = "agent")
    @PatchMapping("/{id}")
    public AgentProfileApi.AgentProfileView update(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long id,
            @RequestBody AgentProfileApi.AgentProfileInput input) {
        return agentProfileApi.update(user.workspaceId(), id, input);
    }

    @AuditAction(action = "agent.delete", description = "删除 Agent", targetType = "agent")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long id) {
        agentProfileApi.delete(user.workspaceId(), id);
        return ResponseEntity.noContent().build();
    }
}
