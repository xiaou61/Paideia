package io.github.xiaou61.account.internal.passwordreset;

import java.time.Instant;
import java.util.Optional;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 重置口令令牌的状态访问。SQL 只写在这里。
 *
 * <p>与 {@code RefreshTokenMapper} 同一套约定：库里只有 SHA-256，明文只出现在邮件链接里。
 */
@Mapper
public interface PasswordResetTokenMapper {

    @Insert("""
            INSERT INTO password_reset_tokens (user_id, token_hash, expires_at)
            VALUES (#{userId}, #{tokenHash}, #{expiresAt})
            """)
    int insert(@Param("userId") long userId,
               @Param("tokenHash") String tokenHash,
               @Param("expiresAt") Instant expiresAt);

    /**
     * 作废某一枚令牌（用于"这封邮件没发出去"的失败回滚）。
     *
     * <p>与 {@link #invalidateOlderForUser} 方向相反：只动指定的那一枚。发信失败时新的那枚
     * 令牌用户根本没见过，留着只会变成一枚永远躺在库里、谁也不知道的可用链接。
     */
    @Update("""
            UPDATE password_reset_tokens SET used_at = #{usedAt}
            WHERE token_hash = #{tokenHash} AND used_at IS NULL
            """)
    int invalidateByHash(@Param("tokenHash") String tokenHash, @Param("usedAt") Instant usedAt);

    /**
     * 作废该用户除「最新一枚」之外的所有未用令牌。
     *
     * <p><b>为什么是「保留最新」而不是「保留传入的这一枚」</b>（2026-11-29 修）：原来写的是
     * {@code token_hash <> #{keepTokenHash}}，而调用点在后台发信任务里——单线程队列的执行顺序
     * 与请求到达顺序并不严格一致。两个请求交叉时，"后执行的任务"可能最早那次申请的，于是
     * 最终出现两枚同时有效（或把最新那枚作废、留下旧的）。改成按 {@code MAX(id)} 保留，
     * 语句本身就是幂等的：谁先谁后跑，收敛到的都是同一个状态。
     *
     * <p>放在发信成功之后调用，语义不变：发信失败时旧链接继续可用，用户手上始终有一条能用。
     */
    @Update("""
            UPDATE password_reset_tokens t
            JOIN (SELECT MAX(id) AS keep_id FROM password_reset_tokens
                  WHERE user_id = #{userId} AND used_at IS NULL) m
              ON t.id <> m.keep_id
            SET t.used_at = #{usedAt}
            WHERE t.user_id = #{userId} AND t.used_at IS NULL
            """)
    int invalidateOlderForUser(@Param("userId") long userId, @Param("usedAt") Instant usedAt);

    /**
     * 原子消费一枚令牌：只有"未使用且未过期"才会被改成已使用，返回 1 的那次才算抢到。
     *
     * <p>用一条带条件的 UPDATE 而不是"先读再写"：两个并发请求拿着同一个链接时，
     * 先读再写会让两边都通过，这里只有一个能拿到 1。
     */
    @Update("""
            UPDATE password_reset_tokens SET used_at = #{now}
            WHERE token_hash = #{tokenHash} AND used_at IS NULL AND expires_at > #{now}
            """)
    int consume(@Param("tokenHash") String tokenHash, @Param("now") Instant now);

    /** 消费之后反查持有人；令牌已被本次请求占用，因此这里不需要再带条件。 */
    @Select("SELECT user_id FROM password_reset_tokens WHERE token_hash = #{tokenHash}")
    Optional<Long> findUserIdByHash(@Param("tokenHash") String tokenHash);

    /** 清理已过期的记录。已使用但未过期的行留着，用于回答"这枚令牌为什么不能用"。 */
    @Delete("DELETE FROM password_reset_tokens WHERE expires_at < #{before}")
    int deleteExpiredBefore(@Param("before") Instant before);
}
