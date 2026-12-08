package io.github.xiaou61.knowledge.internal.assessment;

import java.time.Instant;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 「懂了」提取验证的账本（WORK-093）。
 *
 * <p>只追加、不更新：一次验证一行，历史本身就是资产。指标（验证完成率、懂了却答错的比例）
 * 直接从这张表用 SQL 统计，不另做埋点。
 *
 * <p>每一条查询都带 {@code user_id}，与 {@link SelfAssessmentMapper} 同一条纪律：
 * 隔离靠数据过滤，不靠调用方记得过滤。
 */
@Mapper
public interface SelfAssessmentCheckMapper {

    @Insert("""
            INSERT INTO self_assessment_checks
                (user_id, entry_id, level_at_check, block_key, question_key, fingerprint,
                 source, correct, latency_ms, judged_by, created_at)
            VALUES (#{userId}, #{entryId}, #{levelAtCheck}, #{blockKey}, #{questionKey}, #{fingerprint},
                    #{source}, #{correct}, #{latencyMs}, #{judgedBy}, #{now})
            """)
    int insert(@Param("userId") long userId, @Param("entryId") long entryId,
               @Param("levelAtCheck") String levelAtCheck,
               @Param("blockKey") String blockKey, @Param("questionKey") String questionKey,
               @Param("fingerprint") String fingerprint, @Param("source") String source,
               @Param("correct") boolean correct, @Param("latencyMs") int latencyMs,
               @Param("judgedBy") String judgedBy, @Param("now") Instant now);

    /** 该条目最近一次验证的时间；从没验过返回 null。冷却判定只看这一条。 */
    @Select("""
            SELECT MAX(created_at) FROM self_assessment_checks
            WHERE user_id = #{userId} AND entry_id = #{entryId}
            """)
    Instant lastCheckAt(@Param("userId") long userId, @Param("entryId") long entryId);
}
