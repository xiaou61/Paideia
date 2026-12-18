package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.kernel.api.admin.SlotAdminApi;
import io.github.xiaou61.plugento.kernel.api.admin.SlotView;
import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import io.github.xiaou61.plugento.kernel.api.slot.SlotType;
import io.github.xiaou61.plugento.kernel.extension.ExtensionManager;
import io.github.xiaou61.plugento.kernel.persistence.CapabilityBindingMapper;
import io.github.xiaou61.plugento.kernel.persistence.CapabilityBindingRow;
import io.github.xiaou61.plugento.kernel.slot.SlotRegistry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 槽位绑定管理：列出当前绑定与可选实现，切换后写 capability_bindings。 */
@Service
public class SlotAdminService implements SlotAdminApi {

    private final SlotRegistry slotRegistry;
    private final ExtensionManager extensionManager;
    private final CapabilityBindingMapper bindingMapper;

    public SlotAdminService(SlotRegistry slotRegistry,
            ExtensionManager extensionManager,
            CapabilityBindingMapper bindingMapper) {
        this.slotRegistry = slotRegistry;
        this.extensionManager = extensionManager;
        this.bindingMapper = bindingMapper;
    }

    @Override
    public List<SlotView> list() {
        List<SlotView> out = new ArrayList<>();
        for (SlotType type : SlotType.values()) {
            List<String> available = slotRegistry.available(type);
            if (available.isEmpty()) {
                continue;
            }
            List<SlotView.SlotOption> options = available.stream()
                    .map(id -> new SlotView.SlotOption(id,
                            extensionManager.find(id).map(m -> m.name()).orElse(id)))
                    .toList();
            String current = slotRegistry.activeExtension(type).orElse(null);
            out.add(new SlotView(type.name(), current, options));
        }
        return out;
    }

    @Override
    @Transactional
    public void bind(long workspaceId, String slotText, String extensionId) {
        SlotType type;
        try {
            type = SlotType.valueOf(slotText == null ? "" : slotText.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("未知槽位：" + slotText);
        }
        if (slotRegistry.available(type).stream().noneMatch(id -> id.equals(extensionId))) {
            throw new NotFoundException("槽位没有可用的扩展实现：" + extensionId);
        }
        slotRegistry.bind(type, extensionId);

        bindingMapper.deleteBySlot(workspaceId, type.name());
        CapabilityBindingRow row = new CapabilityBindingRow();
        row.workspaceId = workspaceId;
        row.slot = type.name();
        row.extensionId = extensionId;
        row.priority = 100;
        row.enabled = true;
        row.createdAt = Instant.now();
        bindingMapper.insert(row);
    }
}
