package io.github.xiaou61.plugento.common.util;

import tools.jackson.databind.ObjectMapper;

/** 共享的 Jackson 3 ObjectMapper 与序列化辅助，避免每个类各自 new 一份。 */
public final class Json {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private Json() {}

    public static ObjectMapper mapper() {
        return MAPPER;
    }

    public static String stringify(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 序列化失败", e);
        }
    }

    /** 用于落库 JSON 列等容忍失败的场景：失败时返回给定兜底串。 */
    public static String stringifyOrFallback(Object value, String fallback) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            return fallback;
        }
    }
}
