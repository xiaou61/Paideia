package io.github.xiaou61.plugento.kernel.persistence;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AuditLogMapper {

    @Insert("""
            INSERT INTO audit_logs (workspace_id, actor_id, actor_username, actor_display_name, actor_role,
                                    action, description, http_method, path, request_json, changes_json,
                                    target_type, target_id, status_code, success, error_message, ip, user_agent, created_at)
            VALUES (#{workspaceId}, #{actorId}, #{actorUsername}, #{actorDisplayName}, #{actorRole},
                    #{action}, #{description}, #{httpMethod}, #{path}, #{requestJson}, #{changesJson},
                    #{targetType}, #{targetId}, #{statusCode}, #{success}, #{errorMessage}, #{ip}, #{userAgent}, #{createdAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(AuditLogRow row);

    @Select("""
            <script>
            SELECT COUNT(*) FROM audit_logs
            WHERE (workspace_id = #{workspaceId} OR workspace_id = 0)
            <if test="keyword != null and keyword != ''">
              AND (actor_username LIKE CONCAT('%', #{keyword}, '%')
                   OR actor_display_name LIKE CONCAT('%', #{keyword}, '%')
                   OR description LIKE CONCAT('%', #{keyword}, '%')
                   OR action LIKE CONCAT('%', #{keyword}, '%')
                   OR path LIKE CONCAT('%', #{keyword}, '%')
                   OR target_id LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            <if test="action != null and action != ''">AND action = #{action}</if>
            <if test="success != null">AND success = #{success}</if>
            </script>
            """)
    long countPage(@Param("workspaceId") long workspaceId,
            @Param("keyword") String keyword,
            @Param("action") String action,
            @Param("success") Boolean success);

    @Select("""
            <script>
            SELECT id, workspace_id, actor_id, actor_username, actor_display_name, actor_role,
                   action, description, http_method, path, request_json, changes_json,
                   target_type, target_id, status_code, success, error_message, ip, user_agent, created_at
            FROM audit_logs
            WHERE (workspace_id = #{workspaceId} OR workspace_id = 0)
            <if test="keyword != null and keyword != ''">
              AND (actor_username LIKE CONCAT('%', #{keyword}, '%')
                   OR actor_display_name LIKE CONCAT('%', #{keyword}, '%')
                   OR description LIKE CONCAT('%', #{keyword}, '%')
                   OR action LIKE CONCAT('%', #{keyword}, '%')
                   OR path LIKE CONCAT('%', #{keyword}, '%')
                   OR target_id LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            <if test="action != null and action != ''">AND action = #{action}</if>
            <if test="success != null">AND success = #{success}</if>
            ORDER BY id DESC LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<AuditLogRow> listPage(@Param("workspaceId") long workspaceId,
            @Param("keyword") String keyword,
            @Param("action") String action,
            @Param("success") Boolean success,
            @Param("limit") int limit,
            @Param("offset") long offset);

    @Select("""
            SELECT id, workspace_id, actor_id, actor_username, actor_display_name, actor_role,
                   action, description, http_method, path, request_json, changes_json,
                   target_type, target_id, status_code, success, error_message, ip, user_agent, created_at
            FROM audit_logs
            WHERE (workspace_id = #{workspaceId} OR workspace_id = 0)
              AND ((target_type = 'run' AND target_id = #{runId})
                   OR (action = 'run.start' AND path = CONCAT('/api/v1/sessions/', #{sessionId}, '/runs')))
            ORDER BY id DESC LIMIT 50
            """)
    List<AuditLogRow> listForRun(@Param("workspaceId") long workspaceId,
            @Param("sessionId") long sessionId,
            @Param("runId") long runId);
}
