package io.github.xiaou61.plugento.kernel.api.admin;

import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.time.Instant;

/** 操作日志端口：统一记录登录与所有写操作，供管理端分页查询。 */
public interface AuditLogApi {

    record AuditLogEntry(
            long workspaceId,
            Long actorId,
            String actorUsername,
            String actorDisplayName,
            String actorRole,
            String action,
            String description,
            String httpMethod,
            String path,
            String targetType,
            String targetId,
            Integer statusCode,
            boolean success,
            String errorMessage,
            String requestJson,
            String changesJson,
            String ip,
            String userAgent) {}

    record AuditLogView(
            long id,
            Long actorId,
            String actorUsername,
            String actorDisplayName,
            String actorRole,
            String action,
            String description,
            String httpMethod,
            String path,
            String targetType,
            String targetId,
            Integer statusCode,
            boolean success,
            String errorMessage,
            String requestJson,
            String changesJson,
            String ip,
            String userAgent,
            Instant createdAt) {}

    void record(AuditLogEntry entry);

    PageResult<AuditLogView> list(long workspaceId, String keyword, String action, Boolean success, PageQuery query);
}
