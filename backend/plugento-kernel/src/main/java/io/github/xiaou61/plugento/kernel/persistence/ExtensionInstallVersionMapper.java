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
public interface ExtensionInstallVersionMapper {

    @Select("""
            SELECT id, installation_id, version, manifest_json, package_path, active, installed_at
            FROM extension_install_versions WHERE installation_id = #{installationId}
            ORDER BY id DESC
            """)
    List<ExtensionInstallVersionRow> listByInstallation(@Param("installationId") long installationId);

    @Select("""
            SELECT id, installation_id, version, manifest_json, package_path, active, installed_at
            FROM extension_install_versions WHERE installation_id = #{installationId} AND version = #{version}
            ORDER BY id DESC LIMIT 1
            """)
    Optional<ExtensionInstallVersionRow> findByVersion(@Param("installationId") long installationId,
            @Param("version") String version);

    @Insert("""
            INSERT INTO extension_install_versions (installation_id, version, manifest_json, package_path,
                                                    active, installed_at)
            VALUES (#{installationId}, #{version}, #{manifestJson}, #{packagePath}, #{active}, #{installedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ExtensionInstallVersionRow row);

    @Update("UPDATE extension_install_versions SET active = 0 WHERE installation_id = #{installationId}")
    int clearActive(@Param("installationId") long installationId);

    @Update("UPDATE extension_install_versions SET active = 1 WHERE id = #{id}")
    int activate(@Param("id") long id);
}
