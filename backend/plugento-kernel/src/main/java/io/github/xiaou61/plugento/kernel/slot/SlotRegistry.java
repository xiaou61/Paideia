package io.github.xiaou61.plugento.kernel.slot;

import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * 槽位注册表：内核只通过契约取实现，不引用任何 builtin 类。
 * 同一槽位可登记多个实现，active 记录当前绑定；管理端可以改绑定（capability_bindings 持久化）。
 */
@Component
public class SlotRegistry {

    public record Registration(String extensionId, Object provider) {}

    private final Map<SlotType, Map<String, Registration>> providers = new ConcurrentHashMap<>();
    private final Map<SlotType, String> active = new ConcurrentHashMap<>();

    /** 登记实现并设为当前绑定（测试里覆盖默认实现也走这里）。 */
    public <T> void register(SlotType slot, String extensionId, Class<T> contract, T provider) {
        if (provider == null || !contract.isInstance(provider)) {
            throw new IllegalArgumentException("槽位 " + slot + " 的实现类型不匹配：" + contract.getName());
        }
        providers.computeIfAbsent(slot, key -> new ConcurrentHashMap<>())
                .put(extensionId, new Registration(extensionId, provider));
        active.put(slot, extensionId);
    }

    /** 只登记实现，不改变当前绑定。 */
    public <T> void offer(SlotType slot, String extensionId, Class<T> contract, T provider) {
        if (provider == null || !contract.isInstance(provider)) {
            throw new IllegalArgumentException("槽位 " + slot + " 的实现类型不匹配：" + contract.getName());
        }
        providers.computeIfAbsent(slot, key -> new ConcurrentHashMap<>())
                .put(extensionId, new Registration(extensionId, provider));
        active.putIfAbsent(slot, extensionId);
    }

    public <T> T get(SlotType slot, Class<T> contract) {
        String extensionId = active.get(slot);
        if (extensionId == null) {
            throw new IllegalStateException("槽位未绑定实现：" + slot);
        }
        Registration registration = providers.getOrDefault(slot, Map.of()).get(extensionId);
        if (registration == null) {
            throw new IllegalStateException("槽位绑定的实现不存在：" + slot + " -> " + extensionId);
        }
        return contract.cast(registration.provider());
    }

    public boolean isBound(SlotType slot) {
        return active.containsKey(slot);
    }

    public Map<SlotType, String> activeExtensions() {
        Map<SlotType, String> out = new EnumMap<>(SlotType.class);
        out.putAll(active);
        return out;
    }

    public Optional<String> activeExtension(SlotType slot) {
        return Optional.ofNullable(active.get(slot));
    }

    public List<String> available(SlotType slot) {
        return providers.getOrDefault(slot, Map.of()).keySet().stream().sorted().toList();
    }

    /** 切换槽位绑定到已登记的某个实现。 */
    public void bind(SlotType slot, String extensionId) {
        if (!providers.getOrDefault(slot, Map.of()).containsKey(extensionId)) {
            throw new IllegalArgumentException("槽位 " + slot + " 没有已登记的扩展：" + extensionId);
        }
        active.put(slot, extensionId);
    }
}
