package io.github.xiaou61.plugento.external.persistence;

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
public interface ExternalAgentMapper {

    String COLUMNS = "id, workspace_id, runtime_key, name, icon, category, description, protocol, command_json, "
            + "env_json, secret_env_enc, sandbox_mode, sandbox_image, permission_mode, enabled, created_at, updated_at";

    @Select("SELECT COUNT(*) FROM agent_runtimes WHERE workspace_id = #{workspaceId}")
    long countByWorkspace(@Param("workspaceId") long workspaceId);

    @Select("SELECT " + COLUMNS + " FROM agent_runtimes WHERE workspace_id = #{workspaceId} "
            + "ORDER BY id ASC LIMIT #{limit} OFFSET #{offset}")
    List<ExternalAgentRow> listPageByWorkspace(@Param("workspaceId") long workspaceId,
            @Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT " + COLUMNS + " FROM agent_runtimes WHERE workspace_id = #{workspaceId} AND enabled = 1 "
            + "ORDER BY id ASC")
    List<ExternalAgentRow> listEnabledByWorkspace(@Param("workspaceId") long workspaceId);

    @Select("SELECT " + COLUMNS + " FROM agent_runtimes WHERE id = #{id} AND workspace_id = #{workspaceId}")
    Optional<ExternalAgentRow> findById(@Param("id") long id, @Param("workspaceId") long workspaceId);

    @Select("SELECT " + COLUMNS + " FROM agent_runtimes WHERE workspace_id = #{workspaceId} AND runtime_key = #{runtimeKey} LIMIT 1")
    Optional<ExternalAgentRow> findByRuntimeKey(@Param("workspaceId") long workspaceId,
            @Param("runtimeKey") String runtimeKey);

    @Insert("""
            INSERT INTO agent_runtimes (workspace_id, runtime_key, name, icon, category, description, protocol,
                                        command_json, env_json, secret_env_enc, sandbox_mode, sandbox_image,
                                        permission_mode, enabled, created_at, updated_at)
            VALUES (#{workspaceId}, #{runtimeKey}, #{name}, #{icon}, #{category}, #{description}, #{protocol},
                    #{commandJson}, #{envJson}, #{secretEnvEnc}, #{sandboxMode}, #{sandboxImage},
                    #{permissionMode}, #{enabled}, #{createdAt}, #{updatedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ExternalAgentRow row);

    @Update("""
            UPDATE agent_runtimes SET runtime_key = #{runtimeKey}, name = #{name}, icon = #{icon},
                   category = #{category}, description = #{description}, protocol = #{protocol},
                   command_json = #{commandJson}, env_json = #{envJson}, secret_env_enc = #{secretEnvEnc},
                   sandbox_mode = #{sandboxMode}, sandbox_image = #{sandboxImage},
                   permission_mode = #{permissionMode}, enabled = #{enabled}, updated_at = #{updatedAt}
            WHERE id = #{id} AND workspace_id = #{workspaceId}
            """)
    int update(ExternalAgentRow row);

    @Delete("DELETE FROM agent_runtimes WHERE id = #{id} AND workspace_id = #{workspaceId}")
    int delete(@Param("id") long id, @Param("workspaceId") long workspaceId);
}
