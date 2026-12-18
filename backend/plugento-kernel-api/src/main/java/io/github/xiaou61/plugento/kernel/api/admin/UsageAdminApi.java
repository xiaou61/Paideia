package io.github.xiaou61.plugento.kernel.api.admin;

import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.time.Instant;

public interface UsageAdminApi {

    record UsageSummary(long requests, long promptTokens, long completionTokens, double avgLatencyMs) {}

    record UsageRecordView(long id, Long runId, String model, int promptTokens, int completionTokens,
            long latencyMs, Instant createdAt) {}

    PageResult<UsageRecordView> list(long workspaceId, PageQuery query);

    UsageSummary summary(long workspaceId);
}
