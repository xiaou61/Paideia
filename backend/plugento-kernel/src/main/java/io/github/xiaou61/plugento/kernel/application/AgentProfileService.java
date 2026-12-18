package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.kernel.api.admin.AgentProfileApi;
import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import io.github.xiaou61.plugento.kernel.persistence.AgentProfileMapper;
import io.github.xiaou61.plugento.kernel.persistence.AgentProfileRow;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AgentProfileService implements AgentProfileApi {

    private final AgentProfileMapper mapper;

    public AgentProfileService(AgentProfileMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public PageResult<AgentProfileView> list(long workspaceId, PageQuery query) {
        long total = mapper.countByWorkspace(workspaceId);
        List<AgentProfileView> items = mapper.listPageByWorkspace(workspaceId, query.size(), query.offset())
                .stream().map(this::toView).toList();
        return PageResult.of(items, total, query);
    }

    @Override
    @Transactional
    public AgentProfileView create(long workspaceId, AgentProfileInput input) {
        if (input == null || input.name() == null || input.name().isBlank()) {
            throw new IllegalArgumentException("助手名称不能为空");
        }
        if (input.systemPrompt() == null || input.systemPrompt().isBlank()) {
            throw new IllegalArgumentException("系统提示词不能为空");
        }
        boolean isDefault = Boolean.TRUE.equals(input.isDefault());
        if (isDefault) {
            mapper.clearDefault(workspaceId);
        }
        Instant now = Instant.now();
        AgentProfileRow row = new AgentProfileRow();
        row.workspaceId = workspaceId;
        row.name = input.name().trim();
        row.description = input.description();
        row.systemPrompt = input.systemPrompt();
        row.modelProfileId = input.modelProfileId();
        row.isDefault = isDefault;
        row.enabled = input.enabled() == null || input.enabled();
        row.createdAt = now;
        row.updatedAt = now;
        mapper.insert(row);
        return toView(row);
    }

    @Override
    @Transactional
    public AgentProfileView update(long workspaceId, long id, AgentProfileInput input) {
        AgentProfileRow row = mapper.findById(id, workspaceId)
                .orElseThrow(() -> new NotFoundException("助手不存在"));
        if (input != null) {
            if (input.name() != null && !input.name().isBlank()) {
                row.name = input.name().trim();
            }
            if (input.description() != null) {
                row.description = input.description();
            }
            if (input.systemPrompt() != null && !input.systemPrompt().isBlank()) {
                row.systemPrompt = input.systemPrompt();
            }
            if (input.modelProfileId() != null) {
                row.modelProfileId = input.modelProfileId();
            }
            if (input.enabled() != null) {
                row.enabled = input.enabled();
            }
            if (Boolean.TRUE.equals(input.isDefault())) {
                mapper.clearDefault(workspaceId);
                row.isDefault = true;
            } else if (Boolean.FALSE.equals(input.isDefault())) {
                row.isDefault = false;
            }
        }
        row.updatedAt = Instant.now();
        mapper.update(row);
        return toView(row);
    }

    @Override
    public void delete(long workspaceId, long id) {
        if (mapper.delete(id, workspaceId) == 0) {
            throw new NotFoundException("助手不存在");
        }
    }

    private AgentProfileView toView(AgentProfileRow row) {
        return new AgentProfileView(row.id, row.name, row.description, row.systemPrompt,
                row.modelProfileId, Boolean.TRUE.equals(row.isDefault), Boolean.TRUE.equals(row.enabled));
    }
}
