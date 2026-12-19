package io.github.xiaou61.plugento.account.internal.persistence;

import java.time.Instant;
import java.util.Optional;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AuthSessionMapper {

    @Insert("""
            INSERT INTO auth_sessions (user_id, workspace_id, token_hash, created_at, last_seen_at,
                                       expires_at, ip, user_agent)
            VALUES (#{userId}, #{workspaceId}, #{tokenHash}, #{createdAt}, #{lastSeenAt},
                    #{expiresAt}, #{ip}, #{userAgent})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(AuthSessionRow row);

    @Select("""
            SELECT id, user_id, workspace_id, token_hash, created_at, last_seen_at, expires_at,
                   revoked_at, ip, user_agent
            FROM auth_sessions WHERE token_hash = #{tokenHash}
            """)
    Optional<AuthSessionRow> findByHash(@Param("tokenHash") String tokenHash);

    @Update("UPDATE auth_sessions SET last_seen_at = #{lastSeenAt} WHERE id = #{id}")
    int touch(@Param("id") long id, @Param("lastSeenAt") Instant lastSeenAt);

    @Update("UPDATE auth_sessions SET revoked_at = #{revokedAt} WHERE id = #{id} AND revoked_at IS NULL")
    int revokeById(@Param("id") long id, @Param("revokedAt") Instant revokedAt);

    @Update("UPDATE auth_sessions SET revoked_at = #{revokedAt} WHERE user_id = #{userId} AND revoked_at IS NULL")
    int revokeByUser(@Param("userId") long userId, @Param("revokedAt") Instant revokedAt);
}
