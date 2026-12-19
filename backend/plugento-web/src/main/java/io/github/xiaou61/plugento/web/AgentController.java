package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.AgentProfileApi;
import io.github.xiaou61.plugento.kernel.api.chat.AgentCatalogItem;
import io.github.xiaou61.plugento.kernel.api.execution.AgentCatalogContributor;
import java.util.ArrayList;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 工作台可用 Agent 目录：内核自建 Agent + 各可选模块贡献的 Agent（如外部 Agent）。 */
@RestController
@RequestMapping("/api/v1/agents")
public class AgentController {

    private final AgentProfileApi agentProfileApi;
    private final List<AgentCatalogContributor> catalogContributors;

    public AgentController(AgentProfileApi agentProfileApi, List<AgentCatalogContributor> catalogContributors) {
        this.agentProfileApi = agentProfileApi;
        this.catalogContributors = catalogContributors;
    }

    @GetMapping
    public List<AgentCatalogItem> list(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user) {
        List<AgentCatalogItem> out = new ArrayList<>();
        for (AgentProfileApi.AgentProfileView view : agentProfileApi.listEnabled(user.workspaceId())) {
            String runtimeKind = view.runtimeKind();
            boolean nativeRuntime = "NATIVE".equals(runtimeKind);
            out.add(new AgentCatalogItem(view.id(), nativeRuntime ? "NATIVE" : "EXTERNAL", null, null,
                    view.name(), view.description(), view.systemPrompt(), view.modelProfileId(),
                    view.isDefault(), view.enabled(), view.icon(), view.category(), view.skillKeys(),
                    null, null, null, runtimeKind));
        }
        for (AgentCatalogContributor contributor : catalogContributors) {
            out.addAll(contributor.listAgents(user.workspaceId()));
        }
        return out;
    }
}
