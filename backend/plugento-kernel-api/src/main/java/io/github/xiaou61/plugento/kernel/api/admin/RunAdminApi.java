package io.github.xiaou61.plugento.kernel.api.admin;

import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.time.Instant;
import java.util.List;

public interface RunAdminApi {

    record RunAdminView(long id, long sessionId, String status, Integer promptTokens,
            Integer completionTokens, String errorCode, String errorMessage,
            Instant startedAt, Instant finishedAt) {}

    record RunStepView(long id, int seq, String type, String toolName, String requestJson,
            String responseJson, String status, String errorMessage, Instant startedAt, Instant finishedAt) {}

    PageResult<RunAdminView> list(long workspaceId, String status, Long sessionId, PageQuery query);

    List<RunStepView> steps(long workspaceId, long runId);
}
