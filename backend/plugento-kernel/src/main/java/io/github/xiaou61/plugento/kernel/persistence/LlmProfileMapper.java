package io.github.xiaou61.plugento.kernel.persistence;

import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface LlmProfileMapper {

    @Select("""
            SELECT id, workspace_id, name, provider_kind, base_url, model, api_key_enc,
                   extra_json, is_default, enabled, created_at, updated_at
            FROM llm_profiles WHERE id = #{id}
            """)
    Optional<LlmProfileRow> findById(@Param("id") long id);

    @Select("""
            SELECT id, workspace_id, name, provider_kind, base_url, model, api_key_enc,
                   extra_json, is_default, enabled, created_at, updated_at
            FROM llm_profiles
            WHERE workspace_id = #{workspaceId} AND enabled = 1
            ORDER BY is_default DESC, id ASC LIMIT 1
            """)
    Optional<LlmProfileRow> findDefaultByWorkspace(@Param("workspaceId") long workspaceId);
}
