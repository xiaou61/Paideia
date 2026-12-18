package io.github.xiaou61.plugento.kernel.api.admin;

import java.time.Instant;
import java.util.List;

public interface RunAdminApi {

    record RunAdminView(long id, long sessionId, String status, Integer promptTokens,
            Integer completionTokens, String errorCode, String errorMessage,
            Instant startedAt, Instant finishedAt) {}

    List<RunAdminView> list(long workspaceId, String status, Long sessionId);
}
