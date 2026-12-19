package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.kernel.api.admin.AuditLogApi;
import io.github.xiaou61.plugento.kernel.api.admin.RunAdminApi;
import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import io.github.xiaou61.plugento.kernel.persistence.RunMapper;
import io.github.xiaou61.plugento.kernel.persistence.RunRow;
import io.github.xiaou61.plugento.kernel.persistence.RunStepMapper;
import io.github.xiaou61.plugento.kernel.trace.TraceQueryService;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class RunAdminService implements RunAdminApi {

    private final RunMapper runMapper;
    private final RunStepMapper runStepMapper;
    private final TraceQueryService traceQueryService;
    private final AuditLogApi auditLogApi;

    public RunAdminService(RunMapper runMapper, RunStepMapper runStepMapper,
            TraceQueryService traceQueryService, AuditLogApi auditLogApi) {
        this.runMapper = runMapper;
        this.runStepMapper = runStepMapper;
        this.traceQueryService = traceQueryService;
        this.auditLogApi = auditLogApi;
    }

    @Override
    public PageResult<RunAdminView> list(long workspaceId, String status, Long sessionId, PageQuery query) {
        long total = runMapper.countByWorkspace(workspaceId, status, sessionId);
        List<RunAdminView> items = runMapper.listPageByWorkspace(workspaceId, status, sessionId,
                        query.size(), query.offset()).stream()
                .map(this::toView)
                .toList();
        return PageResult.of(items, total, query);
    }

    @Override
    public List<RunStepView> steps(long workspaceId, long runId) {
        runMapper.findByIdAndWorkspace(runId, workspaceId)
                .orElseThrow(() -> new NotFoundException("运行记录不存在"));
        return stepsForRun(runId);
    }

    @Override
    public RunTraceView trace(long workspaceId, long runId) {
        RunRow run = runMapper.findByIdAndWorkspace(runId, workspaceId)
                .orElseThrow(() -> new NotFoundException("运行记录不存在"));
        return new RunTraceView(
                traceQueryService.findTraceId(runId),
                toView(run),
                stepsForRun(runId),
                traceQueryService.listEvents(runId),
                auditLogApi.listForRun(workspaceId, run.sessionId, runId));
    }

    private List<RunStepView> stepsForRun(long runId) {
        List<RunStepView> spans = traceQueryService.listSpans(runId);
        if (!spans.isEmpty()) {
            return spans;
        }
        // 兼容历史 run_steps 数据；新 Run 的步骤只写入 Trace 库
        return runStepMapper.listByRun(runId).stream()
                .map(row -> new RunStepView(
                        row.id == null ? 0 : row.id,
                        row.seq == null ? 0 : row.seq,
                        row.type,
                        row.toolName,
                        row.requestJson,
                        row.responseJson,
                        row.status,
                        row.errorMessage,
                        row.startedAt,
                        row.finishedAt))
                .toList();
    }

    private RunAdminView toView(RunRow row) {
        return new RunAdminView(row.id, row.sessionId, row.status, row.promptTokens,
                row.completionTokens, row.errorCode, row.errorMessage, row.startedAt, row.finishedAt);
    }
}
