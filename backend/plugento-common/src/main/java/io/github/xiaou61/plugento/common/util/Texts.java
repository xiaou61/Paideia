package io.github.xiaou61.plugento.common.util;

public final class Texts {

    private Texts() {}

    public static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
