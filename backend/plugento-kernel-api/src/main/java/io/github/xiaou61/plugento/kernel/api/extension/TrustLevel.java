package io.github.xiaou61.plugento.kernel.api.extension;

/** 扩展可信等级：只有 builtin / verified 扩展的只读标注才会被内核信任。 */
public enum TrustLevel {
    BUILTIN,
    VERIFIED,
    COMMUNITY
}
