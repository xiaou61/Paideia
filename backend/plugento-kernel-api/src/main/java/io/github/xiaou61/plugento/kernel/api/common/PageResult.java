package io.github.xiaou61.plugento.kernel.api.common;

import java.util.List;

/** 全站统一分页响应结构：{@code { items, total, page, size }}。 */
public record PageResult<T>(List<T> items, long total, int page, int size) {

    public PageResult {
        items = items == null ? List.of() : List.copyOf(items);
    }

    public static <T> PageResult<T> of(List<T> items, long total, PageQuery query) {
        return new PageResult<>(items, total, query.page(), query.size());
    }

    /** 适用于数据量很小、在内存中组装的列表（如内置扩展、槽位）。 */
    public static <T> PageResult<T> slice(List<T> all, PageQuery query) {
        int from = (int) Math.min(query.offset(), all.size());
        int to = Math.min(from + query.size(), all.size());
        return new PageResult<>(all.subList(from, to), all.size(), query.page(), query.size());
    }
}
