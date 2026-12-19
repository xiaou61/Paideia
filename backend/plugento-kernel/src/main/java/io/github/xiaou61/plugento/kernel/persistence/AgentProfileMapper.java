package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AgentProfileMapper {

    String COLUMNS = "id, workspace_id, name, icon, description, category, runtime_kind, system_prompt, model_profile_id, "
            + "skill_keys_json, is_default, enabled, created_at, updated_at";

    @Select("SELECT COUNT(*) FROM agent_profiles WHERE workspace_id = #{workspaceId}")
    long countByWorkspace(@Param("workspaceId") long workspaceId);

    @Select("SELECT " + COLUMNS + " FROM agent_profiles WHERE workspace_id = #{workspaceId} "
            + "ORDER BY is_default DESC, id ASC LIMIT #{limit} OFFSET #{offset}")
    List<AgentProfileRow> listPageByWorkspace(@Param("workspaceId") long workspaceId,
            @Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT " + COLUMNS + " FROM agent_profiles WHERE workspace_id = #{workspaceId} AND enabled = 1 "
            + "ORDER BY is_default DESC, id ASC")
    List<AgentProfileRow> listEnabledByWorkspace(@Param("workspaceId") long workspaceId);

    @Select("SELECT " + COLUMNS + " FROM agent_profiles WHERE id = #{id} AND workspace_id = #{workspaceId}")
    Optional<AgentProfileRow> findById(@Param("id") long id, @Param("workspaceId") long workspaceId);

    @Select("SELECT " + COLUMNS + " FROM agent_profiles WHERE workspace_id = #{workspaceId} AND name = #{name} LIMIT 1")
    Optional<AgentProfileRow> findByName(@Param("workspaceId") long workspaceId, @Param("name") String name);

    @Select("SELECT " + COLUMNS + " FROM agent_profiles WHERE workspace_id = #{workspaceId} AND enabled = 1 "
            + "ORDER BY is_default DESC, id ASC LIMIT 1")
    Optional<AgentProfileRow> findDefaultByWorkspace(@Param("workspaceId") long workspaceId);

    @Insert("""
            INSERT INTO agent_profiles (workspace_id, name, icon, description, category, runtime_kind, system_prompt,
                                        model_profile_id, skill_keys_json, is_default, enabled, created_at, updated_at)
            VALUES (#{workspaceId}, #{name}, #{icon}, #{description}, #{category}, #{runtimeKind}, #{systemPrompt},
                    #{modelProfileId}, #{skillKeysJson}, #{isDefault}, #{enabled}, #{createdAt}, #{updatedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(AgentProfileRow row);

    @Update("""
            UPDATE agent_profiles SET name = #{name}, icon = #{icon}, description = #{description},
                   category = #{category}, runtime_kind = #{runtimeKind}, system_prompt = #{systemPrompt}, model_profile_id = #{modelProfileId},
                   skill_keys_json = #{skillKeysJson}, is_default = #{isDefault}, enabled = #{enabled},
                   updated_at = #{updatedAt}
            WHERE id = #{id} AND workspace_id = #{workspaceId}
            """)
    int update(AgentProfileRow row);

    @Update("UPDATE agent_profiles SET is_default = 0 WHERE workspace_id = #{workspaceId}")
    int clearDefault(@Param("workspaceId") long workspaceId);

    @Delete("DELETE FROM agent_profiles WHERE id = #{id} AND workspace_id = #{workspaceId}")
    int delete(@Param("id") long id, @Param("workspaceId") long workspaceId);
}
