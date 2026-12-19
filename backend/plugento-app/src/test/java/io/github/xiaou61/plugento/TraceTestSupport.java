package io.github.xiaou61.plugento;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/** 异步 Trace 落库测试辅助：轮询等待 Worker 把事件批量写入 MySQL 追踪表。 */
final class TraceTestSupport {

    private TraceTestSupport() {}

    static String awaitQuery(JdbcTemplate jdbc, String sql, Object... args) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 8000;
        RuntimeException last = null;
        while (System.currentTimeMillis() < deadline) {
            try {
                String value = jdbc.queryForObject(sql, String.class, args);
                if (value != null) {
                    return value;
                }
            } catch (EmptyResultDataAccessException e) {
                last = e;
            }
            Thread.sleep(50);
        }
        if (last != null) {
            throw last;
        }
        return jdbc.queryForObject(sql, String.class, args);
    }

    static int awaitCount(JdbcTemplate jdbc, String sql, int expected, Object... args) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 8000;
        int count = 0;
        while (System.currentTimeMillis() < deadline) {
            Integer value = jdbc.queryForObject(sql, Integer.class, args);
            count = value == null ? 0 : value;
            if (count >= expected) {
                return count;
            }
            Thread.sleep(50);
        }
        return count;
    }
}
