package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.kernel.api.admin.SkillAdminApi;
import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import io.github.xiaou61.plugento.kernel.extension.ExtensionManager;
import io.github.xiaou61.plugento.kernel.persistence.SkillMapper;
import io.github.xiaou61.plugento.kernel.persistence.SkillRow;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SkillAdminService implements SkillAdminApi {

    private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]*$");

    private final SkillMapper mapper;
    private final ExtensionManager extensionManager;

    public SkillAdminService(SkillMapper mapper, ExtensionManager extensionManager) {
        this.mapper = mapper;
        this.extensionManager = extensionManager;
    }

    @Override
    public PageResult<SkillAdminView> list(long workspaceId, PageQuery query) {
        List<SkillAdminView> all = new ArrayList<>();
        for (ExtensionManager.PluginSkill skill : extensionManager.skills()) {
            all.add(new SkillAdminView(null, skill.key(), skill.name(), skill.description(),
                    skill.prompt(), true, true, null));
        }
        for (SkillRow row : mapper.listByWorkspace(workspaceId)) {
            boolean duplicate = all.stream().anyMatch(view -> view.key().equals(row.skillKey));
            if (!duplicate) {
                all.add(toView(row));
            }
        }
        return PageResult.slice(all, query);
    }

    @Override
    @Transactional
    public SkillAdminView create(long workspaceId, SkillAdminInput input) {
        if (input == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        String key = input.key() == null ? "" : input.key().trim();
        String name = input.name() == null ? "" : input.name().trim();
        String prompt = input.promptMd() == null ? "" : input.promptMd();
        if (!KEY_PATTERN.matcher(key).matches()) {
            throw new IllegalArgumentException("技能 Key 只能由小写字母、数字和连字符组成");
        }
        if (name.isBlank()) {
            throw new IllegalArgumentException("技能名称不能为空");
        }
        if (prompt.isBlank()) {
            throw new IllegalArgumentException("技能提示词不能为空");
        }
        if (extensionManager.findSkill(key).isPresent()) {
            throw new IllegalArgumentException("插件已提供同名技能：" + key);
        }
        if (mapper.findByKey(workspaceId, key).isPresent()) {
            throw new IllegalArgumentException("技能 Key 已存在：" + key);
        }
        SkillRow row = new SkillRow();
        row.workspaceId = workspaceId;
        row.skillKey = key;
        row.name = name;
        row.description = input.description() == null ? "" : input.description().trim();
        row.promptMd = prompt;
        row.enabled = input.enabled() == null || input.enabled();
        row.createdAt = Instant.now();
        try {
            mapper.insert(row);
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException("技能 Key 已存在：" + key);
        }
        return toView(row);
    }

    @Override
    @Transactional
    public SkillAdminView update(long workspaceId, long id, SkillAdminInput input) {
        SkillRow row = mapper.findById(id, workspaceId)
                .orElseThrow(() -> new NotFoundException("技能不存在"));
        if (input == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        if (input.key() != null && !input.key().isBlank() && !input.key().trim().equals(row.skillKey)) {
            String key = input.key().trim();
            if (!KEY_PATTERN.matcher(key).matches()) {
                throw new IllegalArgumentException("技能 Key 只能由小写字母、数字和连字符组成");
            }
            if (extensionManager.findSkill(key).isPresent() || mapper.findByKey(workspaceId, key).isPresent()) {
                throw new IllegalArgumentException("技能 Key 已存在：" + key);
            }
            row.skillKey = key;
        }
        if (input.name() != null && !input.name().isBlank()) {
            row.name = input.name().trim();
        }
        if (input.description() != null) {
            row.description = input.description().trim();
        }
        if (input.promptMd() != null && !input.promptMd().isBlank()) {
            row.promptMd = input.promptMd();
        }
        if (input.enabled() != null) {
            row.enabled = input.enabled();
        }
        try {
            mapper.update(row);
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException("技能 Key 已存在：" + row.skillKey);
        }
        return toView(row);
    }

    @Override
    @Transactional
    public void delete(long workspaceId, long id) {
        if (mapper.delete(id, workspaceId) == 0) {
            throw new NotFoundException("技能不存在");
        }
    }

    private static SkillAdminView toView(SkillRow row) {
        return new SkillAdminView(row.id, row.skillKey, row.name,
                row.description == null ? "" : row.description, row.promptMd,
                row.enabled == null || row.enabled, false, row.createdAt);
    }
}
