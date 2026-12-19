package io.github.xiaou61.plugento.kernel.api.admin;

import java.util.List;

public record SlotView(String slot, String label, String description, String currentExtensionId,
        List<SlotOption> options) {

    public record SlotOption(String extensionId, String name) {}

    public SlotView {
        options = options == null ? List.of() : List.copyOf(options);
    }
}
