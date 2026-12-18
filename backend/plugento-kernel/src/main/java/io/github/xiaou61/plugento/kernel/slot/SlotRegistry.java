package io.github.xiaou61.plugento.kernel.slot;

import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * 槽位注册表：内核只通过契约取实现，不引用任何 builtin 类。
 * 内置实现由 app 装配层注册；后续可扩展为按工作区 capability_bindings 选择。
 */
@Component
public class SlotRegistry {

    public record Registration(String extensionId, Object provider) {}

    private final Map<SlotType, Registration> bindings = new ConcurrentHashMap<>();

    public <T> void register(SlotType slot, String extensionId, Class<T> contract, T provider) {
        if (provider == null || !contract.isInstance(provider)) {
            throw new IllegalArgumentException("槽位 " + slot + " 的实现类型不匹配：" + contract.getName());
        }
        bindings.put(slot, new Registration(extensionId, provider));
    }

    public <T> T get(SlotType slot, Class<T> contract) {
        Registration registration = bindings.get(slot);
        if (registration == null) {
            throw new IllegalStateException("槽位未绑定实现：" + slot);
        }
        return contract.cast(registration.provider());
    }

    public boolean isBound(SlotType slot) {
        return bindings.containsKey(slot);
    }

    public Map<SlotType, String> activeExtensions() {
        Map<SlotType, String> out = new java.util.EnumMap<>(SlotType.class);
        bindings.forEach((slot, reg) -> out.put(slot, reg.extensionId()));
        return out;
    }
}
