package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;

public class RunStepRow {
    public Long id;
    public Long runId;
    public Integer seq;
    public String type;
    public Long extensionId;
    public String toolName;
    public String requestJson;
    public String responseJson;
    public String status;
    public String errorMessage;
    public Instant startedAt;
    public Instant finishedAt;
}
