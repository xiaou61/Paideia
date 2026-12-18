package io.github.xiaou61.plugento.kernel.api.extension;

/**
 * 扩展清单（plugin.json）的核心字段。
 * {@code configSchemaJson} 保存 manifest 中 {@code config} 字段的原始 JSON（字段定义数组），
 * 供管理端渲染配置表单并对 secret 字段做加密存储。
 */
public record ExtensionManifest(
        String apiVersion,
        String id,
        String name,
        String version,
        ExtensionKind kind,
        String contractVersion,
        String description,
        String configSchemaJson,
        String minHostVersion) {

    public ExtensionManifest(
            String apiVersion,
            String id,
            String name,
            String version,
            ExtensionKind kind,
            String contractVersion,
            String description) {
        this(apiVersion, id, name, version, kind, contractVersion, description, null, null);
    }
}
