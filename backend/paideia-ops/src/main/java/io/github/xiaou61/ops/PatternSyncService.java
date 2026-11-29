package io.github.xiaou61.ops;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 把 Loki pattern ingester 的模板频次同步成本地「模板字典 + 窗口桶」（WORK-085）。
 *
 * <p>聚类本身交给 Loki（Drain 算法，采集侧成模板），应用只负责三件事：成字典、按检测窗口分桶、
 * 定期清理。这样不引入新进程，也不在应用里重写一遍聚类。
 *
 * <p>幂等：桶按窗口对齐，同步每轮都会用「该窗口的重算值」覆盖同名桶（upsert count = VALUES），
 * 所以几分钟一次的重复同步不会把频次刷成两倍。
 *
 * <p>查询窗口用 {@code lookback-minutes}（默认 60），比检测窗口宽：Loki 的模板查询硬编码
 * 「窗口内累计不足 30 条就剪掉」（{@code minClusterSize = 30}），窗口开太窄本项目根本查不到模板。
 * 窗口内的**每条采样点**按自己的时间戳落桶，所以长窗口不会污染单个桶。
 */
@Service
class PatternSyncService {

    private static final int PATTERN_COLUMN_MAX = 500;

    private final OpsProperties properties;
    private final PatternMapper mapper;
    private final LokiClient loki;
    /**
     * 每个 unit 本轮 Loki 数据是否可信（不可达/取不到数据时为 false）。
     *
     * <p>检测端据此跳过「消失」判定：Loki 抖两个窗口就会让全部模板看起来「一条都没有」，
     * 而基线仍来自历史桶，会把整批模板误判成服务静默（2026-11-22 修复）。
     */
    private final Map<String, Boolean> unitUsable = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicBoolean running =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    @Autowired
    PatternSyncService(OpsProperties properties, PatternMapper mapper) {
        this(properties, mapper, new LokiClient(properties.getLokiUrl(), properties.getQueryTimeoutMs()));
    }

    PatternSyncService(OpsProperties properties, PatternMapper mapper, LokiClient loki) {
        this.properties = properties;
        this.mapper = mapper;
        this.loki = loki;
    }

    /** 同步一轮；返回本轮写入的模板条数（0 表示关闭或没有数据）。 */
    int syncOnce(Instant now) {
        OpsProperties.Patterns cfg = properties.getPatterns();
        if (!cfg.isEnabled()) {
            return 0;
        }
        if (!running.compareAndSet(false, true)) {
            return 0; // 上一轮还没跑完：直接跳过，避免并发重复写同一窗口的桶
        }
        // 每轮开始先把可信标记整体清掉（2026-11-29 修）：之前只在成功进入循环才 put，
        // 本轮若被跳过、或中途抛异常，上一轮残留的 true 会被检测端继续当成「Loki 当时可信」，
        // 在 Loki 真的没数据时把整批模板误判成 DISAPPEARED —— 与这段标记要防的方向相反。
        // 清空是安全方向：未同步完的单位一律按 false（宁可漏报也不误报）。
        unitUsable.clear();
        try {
            int windowMinutes = Math.max(1, cfg.getWindowMinutes());
            long lookbackMinutes = Math.max(windowMinutes, cfg.getLookbackMinutes());
            Instant from = now.minusSeconds(lookbackMinutes * 60L);

            int written = 0;
            for (String unit : cfg.getUnits()) {
                if (unit == null || unit.isBlank()) {
                    continue;
                }
                String selector = "{unit=\"" + unit + ".service\"}";
                List<LokiClient.PatternSeries> series =
                        loki.patterns(selector, from, now, cfg.getMaxTemplates());
                // 空列表既可能是「Loki 挂了/接口不存在」也可能是「窗口内没有模板」，
                // 只有再探一次才知道能不能拿这一轮的数据做「消失」判定
                unitUsable.put(unit, !series.isEmpty() || loki.reachable());
                // 同一段 pattern 文本很可能以多条 series 返回（选择器没按 level 过滤，每个 level 一条），
                // 逐条落桶会被 ON DUPLICATE KEY UPDATE 互相覆盖、频次只等于其中一个 level 的条数。
                // 先按 template_hash 合并（同桶累加）再落库。
                Map<String, PatternAggregate> byHash = new LinkedHashMap<>();
                for (LokiClient.PatternSeries one : series) {
                    String pattern = OpsLogRedactor.redactDocument(one.pattern());
                    PatternAggregate aggregate =
                            byHash.computeIfAbsent(sha256(pattern), key -> new PatternAggregate(pattern));
                    aggregate.add(one, windowMinutes);
                }
                for (Map.Entry<String, PatternAggregate> entry : byHash.entrySet()) {
                    if (writeAggregate(unit, entry.getKey(), entry.getValue(), now)) {
                        written++;
                    }
                }
            }
            purge(now, cfg.getRetentionDays());
            return written;
        } finally {
            running.set(false);
        }
    }

    /** 该 unit 本轮 Loki 数据是否可信（未同步过的一律 false，宁可漏报也不误报）。 */
    boolean isUnitUsable(String unit) {
        return unitUsable.getOrDefault(unit, false);
    }

    /** 把一个模板（已按 template_hash 合并过 level）的采样点按窗口折算成桶并落库；返回是否写入。 */
    private boolean writeAggregate(String unit, String hash, PatternAggregate aggregate, Instant now) {
        if (aggregate.perBucket.isEmpty()) {
            return false;
        }
        String pattern = truncate(aggregate.pattern, PATTERN_COLUMN_MAX);
        // Loki 的 pattern 接口不返回真实样例行；早先这里把 pattern 再截一段塞进 sample_line，
        // 两列内容恒等（只在 pattern 超长时才不同），既没有信息量又白占 1KB 宽度。留 NULL。
        mapper.upsertTemplate(hash, unit, pattern, null, aggregate.first, aggregate.last,
                (int) Math.min(Integer.MAX_VALUE, aggregate.lastCount), aggregate.total, now, now);
        for (Map.Entry<Instant, Long> entry : aggregate.perBucket.entrySet()) {
            ZonedDateTime local = entry.getKey().atZone(ZoneId.systemDefault());
            int dow = local.getDayOfWeek().getValue() % 7; // 0=周日，与 buckets.dow 约定一致
            mapper.upsertBucket(hash, unit, entry.getKey(), dow, local.getHour(),
                    (int) Math.min(Integer.MAX_VALUE, entry.getValue()), now);
        }
        return true;
    }

    /**
     * 同一 template_hash 下多条 series（不同 level）的累加器。
     *
     * <p>桶按时间对齐后累加，{@code total} 与 {@code lastCount} 同样累加——否则频次被系统性低估，
     * 连带影响 {@code FREQ_SPIKE}（突增达不到倍数）与基线均值，进而影响 {@code DISAPPEARED} 判定。
     */
    private static final class PatternAggregate {

        private final String pattern;
        private final Map<Instant, Long> perBucket = new LinkedHashMap<>();
        private Instant first;
        private Instant last;
        private long lastCount;
        private long total;

        private PatternAggregate(String pattern) {
            this.pattern = pattern;
        }

        private void add(LokiClient.PatternSeries series, int windowMinutes) {
            for (LokiClient.PatternSample sample : series.samples()) {
                Instant at = sample.at();
                if (at == null) {
                    continue;
                }
                int count = (int) Math.min(Integer.MAX_VALUE, Math.max(0, sample.count()));
                perBucket.merge(bucketStart(at, windowMinutes), (long) count, Long::sum);
                if (first == null || at.isBefore(first)) {
                    first = at;
                }
                if (last == null || at.isAfter(last)) {
                    last = at;
                    lastCount = count;
                } else if (at.equals(last)) {
                    lastCount += count;
                }
                total += count;
            }
        }
    }

    private void purge(Instant now, int retentionDays) {
        if (retentionDays <= 0) {
            return;
        }
        Instant cutoff = now.minusSeconds(retentionDays * 86_400L);
        mapper.purgeBuckets(cutoff);
        mapper.purgeTemplates(cutoff);
        mapper.purgeAnomalies(cutoff);
    }

    static Instant bucketStart(Instant at, int windowMinutes) {
        long width = Math.max(1, windowMinutes) * 60L;
        long epoch = at.getEpochSecond();
        return Instant.ofEpochSecond(epoch - Math.floorMod(epoch, width));
    }

    static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 不可用", impossible);
        }
    }

    static String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max);
    }
}
