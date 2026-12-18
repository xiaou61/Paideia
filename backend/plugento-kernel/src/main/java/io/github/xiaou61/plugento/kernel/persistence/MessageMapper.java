package io.github.xiaou61.plugento.kernel.persistence;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MessageMapper {

    @Insert("""
            INSERT INTO messages (session_id, role, content, run_id, created_at)
            VALUES (#{sessionId}, #{role}, #{content}, #{runId}, #{createdAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(MessageRow row);

    @Select("""
            SELECT id, session_id, role, content, run_id, created_at
            FROM messages WHERE session_id = #{sessionId} ORDER BY id ASC
            """)
    List<MessageRow> listBySession(@Param("sessionId") long sessionId);
}
