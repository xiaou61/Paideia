package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;
import java.util.List;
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

    @org.apache.ibatis.annotations.Select("SELECT COALESCE(MAX(seq), 0) + 1 FROM run_steps WHERE run_id = #{runId}")
    int nextSeq(@Param("runId") long runId);

    @org.apache.ibatis.annotations.Select("""
            SELECT id, run_id, seq, type, extension_id, tool_name, request_json, response_json,
                   status, error_message, started_at, finished_at
            FROM run_steps WHERE run_id = #{runId} ORDER BY seq ASC, id ASC
            """)
    List<RunStepRow> listByRun(@Param("runId") long runId);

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
