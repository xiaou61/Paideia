package io.github.xiaou61.plugento.kernel.api.admin;

import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.time.Instant;
import java.util.List;

/** 技能管理：合并插件贡献的技能与工作区自定义技能（存 skills 表）。 */
public interface SkillAdminApi {

    record SkillAdminView(
            Long id,
            String key,
            String name,
            String description,
            String promptMd,
            boolean enabled,
            boolean builtin,
            Instant createdAt) {}

    record SkillAdminInput(
            String key,
            String name,
            String description,
            String promptMd,
            Boolean enabled) {}

    record SkillTemplate(
            String key,
            String name,
            String description,
            String promptMd,
            boolean installed) {}

    PageResult<SkillAdminView> list(long workspaceId, PageQuery query);

    List<SkillTemplate> templates(long workspaceId);

    SkillAdminView installTemplate(long workspaceId, String key);

    SkillAdminView create(long workspaceId, SkillAdminInput input);

    SkillAdminView update(long workspaceId, long id, SkillAdminInput input);

    void delete(long workspaceId, long id);
}
