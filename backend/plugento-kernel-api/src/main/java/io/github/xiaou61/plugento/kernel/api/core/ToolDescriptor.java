package io.github.xiaou61.plugento.kernel.api.core;

/**
 * 工具描述。{@code readOnly} / {@code destructive} 来自插件 annotations 或清单，
 * 内核只对 builtin / verified 扩展信任只读标注。
 */
public record ToolDescriptor(
        String name,
        String description,
        String inputSchemaJson,
        boolean readOnly,
        boolean destructive,
        String origin) {}
