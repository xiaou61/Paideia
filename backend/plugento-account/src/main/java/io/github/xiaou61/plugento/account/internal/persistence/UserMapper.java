package io.github.xiaou61.plugento.account.internal.persistence;

import java.util.Optional;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper {

    @Select("""
            SELECT id, username, password_hash, display_name, status, created_at, updated_at
            FROM users WHERE username = #{username}
            """)
    Optional<UserRow> findByUsername(@Param("username") String username);

    @Select("""
            SELECT id, username, password_hash, display_name, status, created_at, updated_at
            FROM users WHERE id = #{id}
            """)
    Optional<UserRow> findById(@Param("id") long id);

    @Insert("""
            INSERT INTO users (username, password_hash, display_name, status, created_at, updated_at)
            VALUES (#{username}, #{passwordHash}, #{displayName}, #{status}, #{createdAt}, #{updatedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(UserRow row);
}
