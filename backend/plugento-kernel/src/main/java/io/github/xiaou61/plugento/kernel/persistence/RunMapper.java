package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface RunMapper {

    @Insert("""
            INSERT INTO runs (session_id, agent_profile_id, agent_kind, external_runtime_id,
                              harness_extension_id, status, skill_key,
                              prompt_tokens, completion_tokens, started_at)
            VALUES (#{sessionId}, #{agentProfileId}, #{agentKind}, #{externalRuntimeId},
                    #{harnessExtensionId}, #{status}, #{skillKey},
                    #{promptTokens}, #{completionTokens}, #{startedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(RunRow row);

    @Select("""
            SELECT id, session_id, agent_profile_id, agent_kind, external_runtime_id, harness_extension_id, status, skill_key,
                   error_code, error_message, prompt_tokens, completion_tokens, started_at, finished_at
            FROM runs WHERE id = #{id}
            """)
    Optional<RunRow> findById(@Param("id") long id);

    @Select("""
            SELECT r.id, r.session_id, r.agent_profile_id, r.agent_kind, r.external_runtime_id, r.harness_extension_id, r.status, r.skill_key,
                   r.error_code, r.error_message, r.prompt_tokens, r.completion_tokens,
                   r.started_at, r.finished_at
            FROM runs r JOIN sessions s ON s.id = r.session_id
            WHERE r.id = #{id} AND s.workspace_id = #{workspaceId}
            """)
    Optional<RunRow> findByIdAndWorkspace(@Param("id") long id, @Param("workspaceId") long workspaceId);

    @Update("""
            UPDATE runs SET status = #{status}, error_code = #{errorCode}, error_message = #{errorMessage},
                            prompt_tokens = #{promptTokens}, completion_tokens = #{completionTokens},
                            finished_at = #{finishedAt}
            WHERE id = #{id}
            """)
    int updateFinished(@Param("id") long id,
            @Param("status") String status,
            @Param("errorCode") String errorCode,
            @Param("errorMessage") String errorMessage,
            @Param("promptTokens") Integer promptTokens,
            @Param("completionTokens") Integer completionTokens,
            @Param("finishedAt") Instant finishedAt);

    @Update("UPDATE runs SET status = #{status} WHERE id = #{id}")
    int updateStatus(@Param("id") long id, @Param("status") String status);

    @Select("""
            <script>
            SELECT COUNT(*)
            FROM runs r JOIN sessions s ON s.id = r.session_id
            WHERE s.workspace_id = #{workspaceId}
            <if test="status != null and status != ''">AND r.status = #{status}</if>
            <if test="sessionId != null">AND r.session_id = #{sessionId}</if>
            </script>
            """)
    long countByWorkspace(@Param("workspaceId") long workspaceId,
            @Param("status") String status, @Param("sessionId") Long sessionId);

    @Select("""
            <script>
            SELECT r.id, r.session_id, r.agent_profile_id, r.agent_kind, r.external_runtime_id, r.harness_extension_id, r.status, r.skill_key,
                   r.error_code, r.error_message, r.prompt_tokens, r.completion_tokens,
                   r.started_at, r.finished_at
            FROM runs r JOIN sessions s ON s.id = r.session_id
            WHERE s.workspace_id = #{workspaceId}
            <if test="status != null and status != ''">AND r.status = #{status}</if>
            <if test="sessionId != null">AND r.session_id = #{sessionId}</if>
            ORDER BY r.id DESC LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<RunRow> listPageByWorkspace(@Param("workspaceId") long workspaceId,
            @Param("status") String status, @Param("sessionId") Long sessionId,
            @Param("limit") int limit, @Param("offset") long offset);
}
