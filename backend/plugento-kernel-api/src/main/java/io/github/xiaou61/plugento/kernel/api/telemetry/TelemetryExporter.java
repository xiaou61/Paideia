package io.github.xiaou61.plugento.kernel.api.telemetry;

import java.util.Map;

/** 遥测槽位契约：把运行 / 工具 / 扩展事件导出到日志、指标或外部 APM。 */
public interface TelemetryExporter {

    void record(String event, Map<String, Object> attributes);
}
