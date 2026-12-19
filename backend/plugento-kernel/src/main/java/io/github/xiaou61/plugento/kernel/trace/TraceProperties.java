package io.github.xiaou61.plugento.kernel.trace;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Agent 运行追踪配置：MySQL 独立数据源、Redis Streams 队列、保留周期与 OTLP 端点。 */
@Component
@ConfigurationProperties(prefix = "plugento.trace")
public class TraceProperties {

    private boolean enabled = true;
    private String jdbcUrl;
    private String username;
    private String password;
    private int maxPoolSize = 5;
    private String redisUrl;
    private String streamKey = "plugento:trace:events";
    private String consumerGroup = "plugento-trace-writers";
    private String consumerName = "writer-1";
    private int queueCapacity = 10000;
    private int batchSize = 200;
    private long flushIntervalMs = 200;
    private long pollTimeoutMs = 200;
    private int rawRetentionDays = 7;
    private int spanRetentionDays = 30;
    private int runRetentionDays = 90;
    private int cleanupIntervalMinutes = 30;
    private String otlpApiKey = "";
    private long otlpDefaultWorkspaceId = 1L;
    private boolean samplingEnabled = true;
    private double samplingRate = 1.0;
    private int otlpGrpcPort = 4317;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getJdbcUrl() {
        return jdbcUrl;
    }

    public void setJdbcUrl(String jdbcUrl) {
        this.jdbcUrl = jdbcUrl;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public int getMaxPoolSize() {
        return maxPoolSize;
    }

    public void setMaxPoolSize(int maxPoolSize) {
        this.maxPoolSize = maxPoolSize;
    }

    public String getRedisUrl() {
        return redisUrl;
    }

    public void setRedisUrl(String redisUrl) {
        this.redisUrl = redisUrl;
    }

    public String getStreamKey() {
        return streamKey;
    }

    public void setStreamKey(String streamKey) {
        this.streamKey = streamKey;
    }

    public String getConsumerGroup() {
        return consumerGroup;
    }

    public void setConsumerGroup(String consumerGroup) {
        this.consumerGroup = consumerGroup;
    }

    public String getConsumerName() {
        return consumerName;
    }

    public void setConsumerName(String consumerName) {
        this.consumerName = consumerName;
    }

    public int getQueueCapacity() {
        return queueCapacity;
    }

    public void setQueueCapacity(int queueCapacity) {
        this.queueCapacity = queueCapacity;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(int batchSize) {
        this.batchSize = batchSize;
    }

    public long getFlushIntervalMs() {
        return flushIntervalMs;
    }

    public void setFlushIntervalMs(long flushIntervalMs) {
        this.flushIntervalMs = flushIntervalMs;
    }

    public long getPollTimeoutMs() {
        return pollTimeoutMs;
    }

    public void setPollTimeoutMs(long pollTimeoutMs) {
        this.pollTimeoutMs = pollTimeoutMs;
    }

    public int getRawRetentionDays() {
        return rawRetentionDays;
    }

    public void setRawRetentionDays(int rawRetentionDays) {
        this.rawRetentionDays = rawRetentionDays;
    }

    public int getSpanRetentionDays() {
        return spanRetentionDays;
    }

    public void setSpanRetentionDays(int spanRetentionDays) {
        this.spanRetentionDays = spanRetentionDays;
    }

    public int getRunRetentionDays() {
        return runRetentionDays;
    }

    public void setRunRetentionDays(int runRetentionDays) {
        this.runRetentionDays = runRetentionDays;
    }

    public int getCleanupIntervalMinutes() {
        return cleanupIntervalMinutes;
    }

    public void setCleanupIntervalMinutes(int cleanupIntervalMinutes) {
        this.cleanupIntervalMinutes = cleanupIntervalMinutes;
    }

    public String getOtlpApiKey() {
        return otlpApiKey;
    }

    public void setOtlpApiKey(String otlpApiKey) {
        this.otlpApiKey = otlpApiKey;
    }

    public long getOtlpDefaultWorkspaceId() {
        return otlpDefaultWorkspaceId;
    }

    public void setOtlpDefaultWorkspaceId(long otlpDefaultWorkspaceId) {
        this.otlpDefaultWorkspaceId = otlpDefaultWorkspaceId;
    }

    public boolean isSamplingEnabled() {
        return samplingEnabled;
    }

    public void setSamplingEnabled(boolean samplingEnabled) {
        this.samplingEnabled = samplingEnabled;
    }

    public double getSamplingRate() {
        return samplingRate;
    }

    public void setSamplingRate(double samplingRate) {
        this.samplingRate = Math.max(0.0, Math.min(1.0, samplingRate));
    }

    public int getOtlpGrpcPort() {
        return otlpGrpcPort;
    }

    public void setOtlpGrpcPort(int otlpGrpcPort) {
        this.otlpGrpcPort = otlpGrpcPort;
    }
}
