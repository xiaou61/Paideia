package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface RunStepMapper {

    @Insert("""
            INSERT INTO run_steps (run_id, seq, type, extension_id, tool_name, request_json,
                                   response_json, status, error_message, started_at, finished_at)
            VALUES (#{runId}, #{seq}, #{type}, #{extensionId}, #{toolName}, #{requestJson},
                    #{responseJson}, #{status}, #{errorMessage}, #{startedAt}, #{finishedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(RunStepRow row);

    @Update("""
            UPDATE run_steps SET status = #{status}, response_json = #{responseJson},
                                 error_message = #{errorMessage}, finished_at = #{finishedAt}
            WHERE id = #{id}
            """)
    int finish(@Param("id") long id,
            @Param("status") String status,
            @Param("responseJson") String responseJson,
            @Param("errorMessage") String errorMessage,
            @Param("finishedAt") Instant finishedAt);
}
