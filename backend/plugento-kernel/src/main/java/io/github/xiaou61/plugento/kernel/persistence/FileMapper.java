package io.github.xiaou61.plugento.kernel.persistence;

import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface FileMapper {

    @Insert("""
            INSERT INTO files (workspace_id, session_id, run_id, kind, name, mime_type, size,
                               sha256, storage_key, created_at)
            VALUES (#{workspaceId}, #{sessionId}, #{runId}, #{kind}, #{name}, #{mimeType}, #{size},
                    #{sha256}, #{storageKey}, #{createdAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(FileRow row);

    @Select("""
            SELECT id, workspace_id, session_id, run_id, kind, name, mime_type, size,
                   sha256, storage_key, created_at
            FROM files WHERE id = #{id} AND workspace_id = #{workspaceId}
            """)
    Optional<FileRow> findByIdAndWorkspace(@Param("id") long id, @Param("workspaceId") long workspaceId);

    @Select("""
            <script>
            SELECT id, workspace_id, session_id, run_id, kind, name, mime_type, size,
                   sha256, storage_key, created_at
            FROM files
            WHERE workspace_id = #{workspaceId} AND id IN
            <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            ORDER BY id ASC
            </script>
            """)
    List<FileRow> findByIdsAndWorkspace(@Param("workspaceId") long workspaceId, @Param("ids") List<Long> ids);

    @Update("""
            UPDATE files SET session_id = #{sessionId}, run_id = #{runId}
            WHERE id = #{id} AND workspace_id = #{workspaceId} AND run_id IS NULL
            """)
    int attachToRun(@Param("id") long id, @Param("workspaceId") long workspaceId,
            @Param("sessionId") long sessionId, @Param("runId") long runId);
}
