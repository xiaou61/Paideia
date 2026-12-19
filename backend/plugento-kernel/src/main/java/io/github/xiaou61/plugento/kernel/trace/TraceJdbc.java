package io.github.xiaou61.plugento.kernel.trace;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 独立 Trace 数据源与连接池（默认同库，可通过 PLUGENTO_TRACE_DB_URL 指向独立库/Schema）。 */
@Component
public class TraceJdbc {

    private static final Logger log = LoggerFactory.getLogger(TraceJdbc.class);

    private final HikariDataSource dataSource;
    private final JdbcTemplate jdbcTemplate;

    public TraceJdbc(TraceProperties properties) {
        HikariDataSource ds = null;
        JdbcTemplate template = null;
        if (properties.isEnabled() && properties.getJdbcUrl() != null && !properties.getJdbcUrl().isBlank()) {
            ds = new HikariDataSource();
            ds.setPoolName("plugento-trace");
            ds.setJdbcUrl(properties.getJdbcUrl());
            ds.setUsername(properties.getUsername());
            ds.setPassword(properties.getPassword());
            ds.setMaximumPoolSize(Math.max(2, properties.getMaxPoolSize()));
            ds.setMinimumIdle(1);
            ds.setConnectionTimeout(5000);
            template = new JdbcTemplate(ds);
        } else {
            log.info("Trace 存储未启用（plugento.trace.enabled=false 或未配置 jdbc-url）");
        }
        this.dataSource = ds;
        this.jdbcTemplate = template;
    }

    public boolean available() {
        return jdbcTemplate != null;
    }

    public JdbcTemplate jdbc() {
        if (jdbcTemplate == null) {
            throw new IllegalStateException("Trace 存储未启用");
        }
        return jdbcTemplate;
    }

    @PreDestroy
    public void close() {
        if (dataSource != null) {
            dataSource.close();
        }
    }
}
