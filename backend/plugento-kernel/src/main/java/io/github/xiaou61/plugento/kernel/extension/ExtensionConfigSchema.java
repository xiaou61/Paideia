package io.github.xiaou61.plugento.kernel.extension;

import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.kernel.api.admin.ExtensionAdminApi.ExtensionConfigField;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.JsonNode;

/** 解析插件清单里 {@code config} 字段定义数组，供管理端展示与进程环境变量注入共用。 */
public final class ExtensionConfigSchema {

    private ExtensionConfigSchema() {}

    public static List<ExtensionConfigField> parse(String configSchemaJson) {
        if (configSchemaJson == null || configSchemaJson.isBlank()) {
            return List.of();
        }
        List<ExtensionConfigField> fields = new ArrayList<>();
        try {
            JsonNode array = Json.mapper().readTree(configSchemaJson);
            if (array == null || !array.isArray()) {
                return List.of();
            }
            for (JsonNode node : array) {
                String key = text(node, "key");
                if (key == null) {
                    continue;
                }
                String type = text(node, "type");
                String kind = type == null ? "string" : type;
                List<String> options = new ArrayList<>();
                JsonNode optionsNode = node.get("options");
                if (optionsNode != null && optionsNode.isArray()) {
                    for (JsonNode option : optionsNode) {
                        options.add(option.asText());
                    }
                }
                fields.add(new ExtensionConfigField(
                        key,
                        text(node, "label") == null ? key : text(node, "label"),
                        kind,
                        "secret".equals(kind),
                        node.path("required").asBoolean(false),
                        text(node, "description") == null ? "" : text(node, "description"),
                        text(node, "default"),
                        options));
            }
        } catch (RuntimeException ignored) {
            return List.of();
        }
        return fields;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText();
        return text.isBlank() ? null : text;
    }
}
