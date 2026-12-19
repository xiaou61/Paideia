package io.github.xiaou61.plugento.kernel.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface LlmProfileMapper {

    @Select("""
            SELECT id, workspace_id, name, provider_kind, base_url, model, context_window, api_key_enc,
                   extra_json, is_default, enabled, created_at, updated_at
            FROM llm_profiles WHERE id = #{id}
            """)
    Optional<LlmProfileRow> findById(@Param("id") long id);

    @Select("""
            SELECT id, workspace_id, name, provider_kind, base_url, model, context_window, api_key_enc,
                   extra_json, is_default, enabled, created_at, updated_at
            FROM llm_profiles WHERE id = #{id} AND workspace_id = #{workspaceId}
            """)
    Optional<LlmProfileRow> findByIdAndWorkspace(@Param("id") long id, @Param("workspaceId") long workspaceId);

    @Select("""
            SELECT id, workspace_id, name, provider_kind, base_url, model, context_window, api_key_enc,
                   extra_json, is_default, enabled, created_at, updated_at
            FROM llm_profiles
            WHERE workspace_id = #{workspaceId} AND enabled = 1
            ORDER BY is_default DESC, id ASC LIMIT 1
            """)
    Optional<LlmProfileRow> findDefaultByWorkspace(@Param("workspaceId") long workspaceId);

    @Select("SELECT COUNT(*) FROM llm_profiles WHERE workspace_id = #{workspaceId}")
    long countByWorkspace(@Param("workspaceId") long workspaceId);

    @Select("""
            SELECT id, workspace_id, name, provider_kind, base_url, model, context_window, api_key_enc,
                   extra_json, is_default, enabled, created_at, updated_at
            FROM llm_profiles WHERE workspace_id = #{workspaceId}
            ORDER BY is_default DESC, id ASC LIMIT #{limit} OFFSET #{offset}
            """)
    List<LlmProfileRow> listPageByWorkspace(@Param("workspaceId") long workspaceId,
            @Param("limit") int limit, @Param("offset") long offset);

    @Insert("""
            INSERT INTO llm_profiles (workspace_id, name, provider_kind, base_url, model, context_window,
                                      api_key_enc, is_default, enabled, created_at, updated_at)
            VALUES (#{workspaceId}, #{name}, #{providerKind}, #{baseUrl}, #{model}, #{contextWindow},
                    #{apiKeyEnc}, #{isDefault}, #{enabled}, #{createdAt}, #{updatedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(LlmProfileRow row);

    @Update("""
            <script>
            UPDATE llm_profiles SET name = #{name}, provider_kind = #{providerKind},
                   base_url = #{baseUrl}, model = #{model}, context_window = #{contextWindow},
                   <if test="apiKeyEnc != null">api_key_enc = #{apiKeyEnc},</if>
                   is_default = #{isDefault}, enabled = #{enabled}, updated_at = #{updatedAt}
            WHERE id = #{id} AND workspace_id = #{workspaceId}
            </script>
            """)
    int update(@Param("id") long id, @Param("workspaceId") long workspaceId,
            @Param("name") String name, @Param("providerKind") String providerKind,
            @Param("baseUrl") String baseUrl, @Param("model") String model,
            @Param("contextWindow") int contextWindow,
            @Param("apiKeyEnc") String apiKeyEnc, @Param("isDefault") boolean isDefault,
            @Param("enabled") boolean enabled, @Param("updatedAt") Instant updatedAt);

    @Update("UPDATE llm_profiles SET is_default = 0 WHERE workspace_id = #{workspaceId}")
    int clearDefault(@Param("workspaceId") long workspaceId);

    @Delete("DELETE FROM llm_profiles WHERE id = #{id} AND workspace_id = #{workspaceId}")
    int delete(@Param("id") long id, @Param("workspaceId") long workspaceId);
}
