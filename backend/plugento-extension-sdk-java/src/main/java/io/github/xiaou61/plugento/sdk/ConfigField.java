package io.github.xiaou61.plugento.sdk;

import io.github.xiaou61.plugento.common.util.Json;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 插件 manifest 中 config 字段的 SDK 描述（会被序列化为管理端可渲染的配置表单 schema）。 */
public record ConfigField(
        String key,
        String label,
        String type,
        boolean required,
        String description,
        String defaultValue,
        List<String> options) {

    public static ConfigField text(String key, String label) {
        return new ConfigField(key, label, "string", false, "", null, List.of());
    }

    public static ConfigField secret(String key, String label) {
        return new ConfigField(key, label, "secret", false, "", null, List.of());
    }

    public static ConfigField number(String key, String label) {
        return new ConfigField(key, label, "number", false, "", null, List.of());
    }

    public static ConfigField toggle(String key, String label) {
        return new ConfigField(key, label, "boolean", false, "", "false", List.of());
    }

    public static ConfigField select(String key, String label, List<String> options) {
        return new ConfigField(key, label, "select", false, "", null, List.copyOf(options));
    }

    public ConfigField asRequired() {
        return new ConfigField(key, label, type, true, description, defaultValue, options);
    }

    public ConfigField description(String value) {
        return new ConfigField(key, label, type, required, value == null ? "" : value, defaultValue, options);
    }

    public ConfigField defaultValue(String value) {
        return new ConfigField(key, label, type, required, description, value, options);
    }

    public String toJson() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("key", key);
        map.put("label", label);
        map.put("type", type);
        map.put("required", required);
        if (description != null && !description.isBlank()) {
            map.put("description", description);
        }
        if (defaultValue != null) {
            map.put("default", defaultValue);
        }
        if (!options.isEmpty()) {
            map.put("options", options);
        }
        return Json.stringify(map);
    }
}
