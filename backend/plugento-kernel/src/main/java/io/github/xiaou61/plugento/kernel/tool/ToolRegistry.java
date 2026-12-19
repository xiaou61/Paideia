package io.github.xiaou61.plugento.kernel.tool;

import io.github.xiaou61.plugento.kernel.api.core.ToolDescriptor;
import io.github.xiaou61.plugento.kernel.api.extension.TrustLevel;
import io.github.xiaou61.plugento.kernel.api.tool.ToolProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 工具提供者注册表：汇总所有已装插件提供的工具，并把 origin / 可信等级一起交给内核。 */
@Component
public class ToolRegistry {

    private static final Logger log = LoggerFactory.getLogger(ToolRegistry.class);

    public record Registration(String extensionId, TrustLevel trustLevel, ToolProvider provider) {}

    public record Resolved(Registration registration, ToolDescriptor descriptor) {}

    private final List<Registration> registrations = new CopyOnWriteArrayList<>();
    private final Set<String> disabled = ConcurrentHashMap.newKeySet();

    public void register(String extensionId, TrustLevel trustLevel, ToolProvider provider) {
        registrations.removeIf(reg -> {
            if (reg.extensionId().equals(extensionId)) {
                resetQuietly(reg.provider());
                return true;
            }
            return false;
        });
        registrations.add(new Registration(extensionId, trustLevel, provider));
        disabled.remove(extensionId);
    }

    /** 扩展配置保存后重置对应提供者，让懒启动的插件进程按新环境变量重连。 */
    public void resetProvider(String extensionId) {
        for (Registration registration : registrations) {
            if (registration.extensionId().equals(extensionId)) {
                resetQuietly(registration.provider());
            }
        }
    }

    private static void resetQuietly(ToolProvider provider) {
        try {
            provider.reset();
        } catch (RuntimeException ignored) {
            // 重置失败不影响后续重新连接
        }
    }

    public void setEnabled(String extensionId, boolean enabled) {
        if (enabled) {
            disabled.remove(extensionId);
        } else {
            disabled.add(extensionId);
        }
    }

    public boolean isEnabled(String extensionId) {
        return !disabled.contains(extensionId);
    }

    public List<ToolDescriptor> listDescriptors() {
        List<ToolDescriptor> out = new ArrayList<>();
        for (Registration registration : registrations) {
            if (disabled.contains(registration.extensionId())) {
                continue;
            }
            try {
                for (ToolDescriptor descriptor : registration.provider().listTools()) {
                    out.add(new ToolDescriptor(
                            descriptor.name(),
                            descriptor.description(),
                            descriptor.inputSchemaJson(),
                            descriptor.readOnly(),
                            descriptor.destructive(),
                            descriptor.origin() == null ? registration.extensionId() : descriptor.origin()));
                }
            } catch (RuntimeException e) {
                log.warn("读取插件工具失败：extension={}，原因={}", registration.extensionId(), e.getMessage());
            }
        }
        return out;
    }

    public Optional<Resolved> resolve(String toolName) {
        if (toolName == null) {
            return Optional.empty();
        }
        for (Registration registration : registrations) {
            if (disabled.contains(registration.extensionId())) {
                continue;
            }
            if (toolName.startsWith(registration.extensionId() + "__")) {
                try {
                    for (ToolDescriptor descriptor : registration.provider().listTools()) {
                        if (toolName.equals(descriptor.name())) {
                            return Optional.of(new Resolved(registration, descriptor));
                        }
                    }
                } catch (RuntimeException e) {
                    log.warn("解析工具失败：extension={}，原因={}", registration.extensionId(), e.getMessage());
                }
            }
        }
        return Optional.empty();
    }

    public List<Registration> registrations() {
        return List.copyOf(registrations);
    }
}
