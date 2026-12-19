package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.AgentProfileApi;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 工作台可用 Agent 列表：所有已登录成员都能读取当前工作区已启用的 Agent。 */
@RestController
@RequestMapping("/api/v1/agents")
public class AgentController {

    private final AgentProfileApi agentProfileApi;

    public AgentController(AgentProfileApi agentProfileApi) {
        this.agentProfileApi = agentProfileApi;
    }

    @GetMapping
    public List<AgentProfileApi.AgentProfileView> list(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user) {
        return agentProfileApi.listEnabled(user.workspaceId());
    }
}
