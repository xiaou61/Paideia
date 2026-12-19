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
public interface SessionMapper {

    @Insert("""
            INSERT INTO sessions (workspace_id, user_id, agent_profile_id, agent_kind, external_runtime_id,
                                  title, created_at, updated_at)
            VALUES (#{workspaceId}, #{userId}, #{agentProfileId}, #{agentKind}, #{externalRuntimeId},
                    #{title}, #{createdAt}, #{updatedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(SessionRow row);

    @Select("""
            SELECT id, workspace_id, user_id, agent_profile_id, agent_kind, external_runtime_id, title, created_at, updated_at
            FROM sessions WHERE id = #{id} AND workspace_id = #{workspaceId} AND user_id = #{userId}
            """)
    Optional<SessionRow> findOwned(@Param("id") long id,
            @Param("workspaceId") long workspaceId, @Param("userId") long userId);

    @Select("""
            SELECT COUNT(*) FROM sessions WHERE workspace_id = #{workspaceId} AND user_id = #{userId}
            """)
    long countOwned(@Param("workspaceId") long workspaceId, @Param("userId") long userId);

    @Select("""
            SELECT id, workspace_id, user_id, agent_profile_id, agent_kind, external_runtime_id, title, created_at, updated_at
            FROM sessions WHERE workspace_id = #{workspaceId} AND user_id = #{userId}
            ORDER BY updated_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}
            """)
    List<SessionRow> listOwnedPage(@Param("workspaceId") long workspaceId, @Param("userId") long userId,
            @Param("limit") int limit, @Param("offset") long offset);

    @Update("UPDATE sessions SET updated_at = #{updatedAt} WHERE id = #{id}")
    int touch(@Param("id") long id, @Param("updatedAt") Instant updatedAt);

    @Delete("DELETE FROM sessions WHERE id = #{id} AND workspace_id = #{workspaceId} AND user_id = #{userId}")
    int deleteOwned(@Param("id") long id, @Param("workspaceId") long workspaceId, @Param("userId") long userId);
}
