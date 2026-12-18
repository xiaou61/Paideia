package io.github.xiaou61.plugento.sdk;

import io.github.xiaou61.plugento.kernel.api.slot.SlotType;

/** 扩展声明的槽位实现绑定；宿主装配时据此注册到 SlotRegistry。 */
public record SlotRegistration(SlotType slot, String extensionId, Class<?> contract, Object provider) {

    public static <T> SlotRegistration of(SlotType slot, String extensionId, Class<T> contract, T provider) {
        if (provider == null || !contract.isInstance(provider)) {
            throw new IllegalArgumentException("槽位 " + slot + " 的实现类型不匹配：" + contract.getName());
        }
        return new SlotRegistration(slot, extensionId, contract, provider);
    }
}
