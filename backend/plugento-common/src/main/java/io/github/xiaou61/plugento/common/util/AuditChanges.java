package io.github.xiaou61.plugento.common.util;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 请求级审计变更采集：写操作在服务层记录 before/after，
 * 由 Web 审计拦截器在请求结束后统一落库并清理当前线程。
 */
public final class AuditChanges {

    private static final ThreadLocal<Map<String, Map<String, Object>>> CURRENT = new ThreadLocal<>();

    private AuditChanges() {}

    public static void record(String target, Object before, Object after) {
        Map<String, Map<String, Object>> changes = CURRENT.get();
        if (changes == null) {
            changes = new LinkedHashMap<>();
            CURRENT.set(changes);
        }
        Map<String, Object> change = new LinkedHashMap<>();
        change.put("before", before);
        change.put("after", after);
        changes.put(target == null || target.isBlank() ? "data" : target, change);
    }

    public static void record(Object before, Object after) {
        record("data", before, after);
    }

    /** 取出并清理当前线程收集的变更，供审计拦截器序列化落库。 */
    public static Map<String, Map<String, Object>> drain() {
        Map<String, Map<String, Object>> changes = CURRENT.get();
        CURRENT.remove();
        return changes == null ? Map.of() : changes;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
