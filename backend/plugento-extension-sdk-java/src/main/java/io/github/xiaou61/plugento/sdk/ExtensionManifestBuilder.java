package io.github.xiaou61.plugento.sdk;

import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionKind;
import io.github.xiaou61.plugento.kernel.api.extension.ExtensionManifest;
import java.util.ArrayList;
import java.util.List;

/** Java 扩展 SDK 的 manifest 构建器，生成与 plugin.json 等价的 ExtensionManifest。 */
public final class ExtensionManifestBuilder {

    private final String id;
    private String apiVersion = "plugento/v1";
    private String name;
    private String version = "0.1.0";
    private ExtensionKind kind = ExtensionKind.TOOL_PLUGIN;
    private String contractVersion = "tools/v1";
    private String description = "";
    private String minHostVersion;
    private final List<ConfigField> configFields = new ArrayList<>();

    private ExtensionManifestBuilder(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public static ExtensionManifestBuilder create(String id, String name) {
        return new ExtensionManifestBuilder(id, name);
    }

    public ExtensionManifestBuilder version(String version) {
        this.version = version;
        return this;
    }

    public ExtensionManifestBuilder kind(ExtensionKind kind) {
        this.kind = kind;
        return this;
    }

    public ExtensionManifestBuilder contractVersion(String contractVersion) {
        this.contractVersion = contractVersion;
        return this;
    }

    public ExtensionManifestBuilder description(String description) {
        this.description = description == null ? "" : description;
        return this;
    }

    public ExtensionManifestBuilder minHostVersion(String minHostVersion) {
        this.minHostVersion = minHostVersion;
        return this;
    }

    public ExtensionManifestBuilder config(ConfigField field) {
        configFields.add(field);
        return this;
    }

    public ExtensionManifest build() {
        if (id == null || name == null || version == null || kind == null) {
            throw new IllegalStateException("manifest 需要 id / name / version / kind");
        }
        String schemaJson = null;
        if (!configFields.isEmpty()) {
            schemaJson = "[" + String.join(",", configFields.stream().map(ConfigField::toJson).toList()) + "]";
            // 校验生成的 JSON 合法
            Json.mapper().readTree(schemaJson);
        }
        return new ExtensionManifest(apiVersion, id.trim(), name.trim(), version.trim(), kind,
                contractVersion, description, schemaJson, minHostVersion);
    }
}
