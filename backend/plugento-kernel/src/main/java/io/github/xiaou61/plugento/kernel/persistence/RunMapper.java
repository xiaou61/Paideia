package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;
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
            INSERT INTO runs (session_id, agent_profile_id, harness_extension_id, status, skill_key,
                              prompt_tokens, completion_tokens, started_at)
            VALUES (#{sessionId}, #{agentProfileId}, #{harnessExtensionId}, #{status}, #{skillKey},
                    #{promptTokens}, #{completionTokens}, #{startedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(RunRow row);

    @Select("""
            SELECT id, session_id, agent_profile_id, harness_extension_id, status, skill_key,
                   error_code, error_message, prompt_tokens, completion_tokens, started_at, finished_at
            FROM runs WHERE id = #{id}
            """)
    Optional<RunRow> findById(@Param("id") long id);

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
}
