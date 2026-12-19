package io.github.xiaou61.plugento.kernel.api.execution;

import io.github.xiaou61.plugento.kernel.api.chat.AgentCatalogItem;
import java.util.List;

/** 可选模块向工作台 Agent 目录贡献自己的 Agent（例如外部 Agent 连接器）。 */
public interface AgentCatalogContributor {

    List<AgentCatalogItem> listAgents(long workspaceId);
}
