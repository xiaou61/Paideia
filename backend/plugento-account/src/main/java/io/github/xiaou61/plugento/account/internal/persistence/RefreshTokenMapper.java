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
public interface RefreshTokenMapper {

    @Insert("""
            INSERT INTO refresh_tokens (user_id, token_hash, family_id, expires_at, created_at)
            VALUES (#{userId}, #{tokenHash}, #{familyId}, #{expiresAt}, #{createdAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(RefreshTokenRow row);

    @Select("""
            SELECT id, user_id, token_hash, family_id, expires_at, revoked_at, created_at
            FROM refresh_tokens WHERE token_hash = #{tokenHash}
            """)
    Optional<RefreshTokenRow> findByHash(@Param("tokenHash") String tokenHash);

    @Update("UPDATE refresh_tokens SET revoked_at = #{revokedAt} WHERE id = #{id} AND revoked_at IS NULL")
    int revokeById(@Param("id") long id, @Param("revokedAt") Instant revokedAt);

    @Update("""
            UPDATE refresh_tokens SET revoked_at = #{revokedAt}
            WHERE family_id = #{familyId} AND revoked_at IS NULL
            """)
    int revokeFamily(@Param("familyId") String familyId, @Param("revokedAt") Instant revokedAt);
}
