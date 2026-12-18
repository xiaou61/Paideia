package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ExtensionInstallationMapper {

    @Select("""
            SELECT id, workspace_id, extension_id, kind, version, trust_level, enabled,
                   runtime_state, installed_by, last_error, created_at, updated_at
            FROM extension_installations WHERE workspace_id = #{workspaceId} AND extension_id = #{extensionId}
            """)
    Optional<ExtensionInstallationRow> find(@Param("workspaceId") long workspaceId,
            @Param("extensionId") String extensionId);

    @Select("""
            SELECT id, workspace_id, extension_id, kind, version, trust_level, enabled,
                   runtime_state, installed_by, last_error, created_at, updated_at
            FROM extension_installations WHERE workspace_id = #{workspaceId}
            ORDER BY extension_id ASC
            """)
    List<ExtensionInstallationRow> listByWorkspace(@Param("workspaceId") long workspaceId);

    @Insert("""
            INSERT INTO extension_installations (workspace_id, extension_id, kind, version, trust_level,
                                                 enabled, runtime_state, installed_by, created_at, updated_at)
            VALUES (#{workspaceId}, #{extensionId}, #{kind}, #{version}, #{trustLevel},
                    #{enabled}, #{runtimeState}, #{installedBy}, #{createdAt}, #{updatedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ExtensionInstallationRow row);

    @Update("UPDATE extension_installations SET enabled = #{enabled}, updated_at = #{updatedAt} WHERE id = #{id}")
    int updateEnabled(@Param("id") long id, @Param("enabled") boolean enabled, @Param("updatedAt") Instant updatedAt);

    @Update("""
            UPDATE extension_installations
            SET version = #{version}, kind = #{kind}, trust_level = #{trustLevel},
                runtime_state = #{runtimeState}, last_error = #{lastError}, updated_at = #{updatedAt}
            WHERE id = #{id}
            """)
    int updateVersionAndState(@Param("id") long id,
            @Param("version") String version,
            @Param("kind") String kind,
            @Param("trustLevel") String trustLevel,
            @Param("runtimeState") String runtimeState,
            @Param("lastError") String lastError,
            @Param("updatedAt") Instant updatedAt);

    @Update("UPDATE extension_installations SET runtime_state = #{runtimeState}, last_error = #{lastError}, updated_at = #{updatedAt} WHERE id = #{id}")
    int updateState(@Param("id") long id, @Param("runtimeState") String runtimeState,
            @Param("lastError") String lastError, @Param("updatedAt") Instant updatedAt);
}
