package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.AgentProfileApi;
import io.github.xiaou61.plugento.kernel.api.chat.AgentCatalogItem;
import io.github.xiaou61.plugento.kernel.api.external.ExternalAgentInfo;
import io.github.xiaou61.plugento.kernel.api.external.ExternalAgentProvider;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 工作台可用 Agent 列表：自建 Agent + 可选模块提供的外部 Agent（kind=EXTERNAL）。 */
@RestController
@RequestMapping("/api/v1/agents")
public class AgentController {

    private final AgentProfileApi agentProfileApi;
    private final ObjectProvider<ExternalAgentProvider> externalAgentProvider;

    public AgentController(AgentProfileApi agentProfileApi,
            ObjectProvider<ExternalAgentProvider> externalAgentProvider) {
        this.agentProfileApi = agentProfileApi;
        this.externalAgentProvider = externalAgentProvider;
    }

    @GetMapping
    public List<AgentCatalogItem> list(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user) {
        List<AgentCatalogItem> out = new ArrayList<>();
        for (AgentProfileApi.AgentProfileView view : agentProfileApi.listEnabled(user.workspaceId())) {
            out.add(new AgentCatalogItem(view.id(), "NATIVE", null, null, view.name(), view.description(),
                    view.systemPrompt(), view.modelProfileId(), view.isDefault(), view.enabled(),
                    view.icon(), view.category(), view.skillKeys(), null, null, null));
        }
        ExternalAgentProvider provider = externalAgentProvider.getIfAvailable();
        if (provider != null && provider.available()) {
            for (ExternalAgentInfo info : provider.listEnabled(user.workspaceId())) {
                out.add(new AgentCatalogItem(info.runtimeId(), "EXTERNAL", info.runtimeId(),
                        info.runtimeKey(), info.name(), info.description(), "", null, false, true,
                        info.icon(), info.category(), List.of(), info.protocol(),
                        info.permissionMode(), info.sandboxMode()));
            }
        }
        return out;
    }
}
