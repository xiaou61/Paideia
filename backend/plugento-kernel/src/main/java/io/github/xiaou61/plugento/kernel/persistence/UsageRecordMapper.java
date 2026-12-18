package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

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

    @Select("SELECT COUNT(*) FROM usage_records WHERE workspace_id = #{workspaceId}")
    long countByWorkspace(@Param("workspaceId") long workspaceId);

    @Select("""
            SELECT id, workspace_id, run_id, model, prompt_tokens, completion_tokens, latency_ms, created_at
            FROM usage_records WHERE workspace_id = #{workspaceId}
            ORDER BY id DESC LIMIT #{limit} OFFSET #{offset}
            """)
    List<UsageRecordRow> listPageByWorkspace(@Param("workspaceId") long workspaceId,
            @Param("limit") int limit, @Param("offset") long offset);

    @Select("""
            SELECT COUNT(*) AS requests,
                   COALESCE(SUM(prompt_tokens), 0) AS promptTokens,
                   COALESCE(SUM(completion_tokens), 0) AS completionTokens,
                   COALESCE(AVG(latency_ms), 0) AS avgLatencyMs
            FROM usage_records WHERE workspace_id = #{workspaceId}
            """)
    UsageSummaryRow summaryByWorkspace(@Param("workspaceId") long workspaceId);
}
