package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.AgentProfileApi;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/agent-profiles")
public class AgentProfileController {

    private final AgentProfileApi agentProfileApi;

    public AgentProfileController(AgentProfileApi agentProfileApi) {
        this.agentProfileApi = agentProfileApi;
    }

    @GetMapping
    public List<AgentProfileApi.AgentProfileView> list(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user) {
        return agentProfileApi.list(user.workspaceId());
    }

    @PostMapping
    public AgentProfileApi.AgentProfileView create(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestBody AgentProfileApi.AgentProfileInput input) {
        return agentProfileApi.create(user.workspaceId(), input);
    }

    @PatchMapping("/{id}")
    public AgentProfileApi.AgentProfileView update(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long id,
            @RequestBody AgentProfileApi.AgentProfileInput input) {
        return agentProfileApi.update(user.workspaceId(), id, input);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long id) {
        agentProfileApi.delete(user.workspaceId(), id);
        return ResponseEntity.noContent().build();
    }
}
