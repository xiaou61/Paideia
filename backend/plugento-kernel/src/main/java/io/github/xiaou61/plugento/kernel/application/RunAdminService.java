package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.kernel.api.admin.RunAdminApi;
import io.github.xiaou61.plugento.kernel.persistence.RunMapper;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class RunAdminService implements RunAdminApi {

    private final RunMapper runMapper;

    public RunAdminService(RunMapper runMapper) {
        this.runMapper = runMapper;
    }

    @Override
    public List<RunAdminView> list(long workspaceId, String status, Long sessionId) {
        return runMapper.listByWorkspace(workspaceId, status, sessionId).stream()
                .map(row -> new RunAdminView(row.id, row.sessionId, row.status, row.promptTokens,
                        row.completionTokens, row.errorCode, row.errorMessage, row.startedAt, row.finishedAt))
                .toList();
    }
}
