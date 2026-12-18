package io.github.xiaou61.plugento.kernel.api.extension;

/** 扩展清单（plugin.json）的核心字段，完整 schema 校验在扩展管理器中完成。 */
public record ExtensionManifest(
        String apiVersion,
        String id,
        String name,
        String version,
        ExtensionKind kind,
        String contractVersion,
        String description) {}
