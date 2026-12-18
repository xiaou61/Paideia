package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface UsageRecordMapper {

    @Insert("""
            INSERT INTO usage_records (workspace_id, run_id, model, prompt_tokens, completion_tokens,
                                       latency_ms, created_at)
            VALUES (#{workspaceId}, #{runId}, #{model}, #{promptTokens}, #{completionTokens},
                    #{latencyMs}, #{createdAt})
            """)
    int insert(@Param("workspaceId") long workspaceId,
            @Param("runId") long runId,
            @Param("model") String model,
            @Param("promptTokens") int promptTokens,
            @Param("completionTokens") int completionTokens,
            @Param("latencyMs") long latencyMs,
            @Param("createdAt") Instant createdAt);
}
