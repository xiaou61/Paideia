package io.github.xiaou61.plugento.account.internal.persistence;

import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MembershipMapper {

    @Select("""
            SELECT id, workspace_id, user_id, role
            FROM memberships WHERE user_id = #{userId} ORDER BY id ASC LIMIT 1
            """)
    Optional<MembershipRow> findFirstByUser(@Param("userId") long userId);
}
