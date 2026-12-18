package io.github.xiaou61.plugento.kernel.persistence;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CapabilityBindingMapper {

    @Delete("DELETE FROM capability_bindings WHERE workspace_id = #{workspaceId} AND slot = #{slot}")
    int deleteBySlot(@Param("workspaceId") long workspaceId, @Param("slot") String slot);

    @Insert("""
            INSERT INTO capability_bindings (workspace_id, slot, extension_id, priority, enabled, created_at)
            VALUES (#{workspaceId}, #{slot}, #{extensionId}, #{priority}, #{enabled}, #{createdAt})
            """)
    int insert(CapabilityBindingRow row);

    @Select("""
            SELECT id, workspace_id, slot, extension_id, priority, enabled, created_at
            FROM capability_bindings WHERE workspace_id = #{workspaceId} ORDER BY slot ASC, priority ASC
            """)
    List<CapabilityBindingRow> listByWorkspace(@Param("workspaceId") long workspaceId);
}
