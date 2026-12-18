package io.github.xiaou61.plugento.kernel.persistence;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ExtensionConfigMapper {

    @Select("""
            SELECT id, installation_id, config_key, value_enc, is_secret, updated_at
            FROM extension_configs WHERE installation_id = #{installationId} ORDER BY config_key ASC
            """)
    List<ExtensionConfigRow> listByInstallation(@Param("installationId") long installationId);

    @Insert("""
            INSERT INTO extension_configs (installation_id, config_key, value_enc, is_secret, updated_at)
            VALUES (#{installationId}, #{configKey}, #{valueEnc}, #{isSecret}, #{updatedAt})
            ON DUPLICATE KEY UPDATE value_enc = VALUES(value_enc), is_secret = VALUES(is_secret),
                                    updated_at = VALUES(updated_at)
            """)
    int upsert(ExtensionConfigRow row);
}
