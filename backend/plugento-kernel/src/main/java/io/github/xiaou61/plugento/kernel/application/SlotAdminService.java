package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.common.util.AuditChanges;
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
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 槽位绑定管理：列出当前绑定与可选实现，切换后写 capability_bindings。 */
@Service
public class SlotAdminService implements SlotAdminApi {

    private record SlotMeta(String label, String description) {}

    private static final Map<SlotType, SlotMeta> SLOT_META = new EnumMap<>(Map.ofEntries(
            Map.entry(SlotType.HARNESS, new SlotMeta("Harness 执行引擎",
                    "决定 Agent 如何规划步骤、调用模型与工具，可替换为外部 ACP Agent")),
            Map.entry(SlotType.MCP_HOST, new SlotMeta("MCP 宿主",
                    "管理 MCP 插件子进程、连接状态与运行日志")),
            Map.entry(SlotType.TOOL_PROVIDER, new SlotMeta("工具提供者",
                    "汇总所有已启用插件贡献的工具，供 Agent 调用")),
            Map.entry(SlotType.MODEL_PROVIDER, new SlotMeta("模型供应商",
                    "适配 OpenAI 兼容等模型协议，负责流式对话与工具调用")),
            Map.entry(SlotType.CONTEXT, new SlotMeta("上下文编排",
                    "拼装系统提示词、技能提示与附件路径等运行上下文")),
            Map.entry(SlotType.CHANNEL, new SlotMeta("消息渠道",
                    "把会话与运行结果投递到 Web 工作台或外部消息渠道")),
            Map.entry(SlotType.TRIGGER, new SlotMeta("触发器",
                    "决定 Run 的发起方式，如手工触发、定时或事件触发")),
            Map.entry(SlotType.EXECUTOR, new SlotMeta("执行器",
                    "决定每个 Run 的并发模型与线程/容器执行方式")),
            Map.entry(SlotType.FILE_STORAGE, new SlotMeta("文件存储",
                    "上传文件与产出文件的持久化存储实现")),
            Map.entry(SlotType.POLICY, new SlotMeta("确认策略",
                    "根据可信等级与工具属性判断执行前是否需要人工确认")),
            Map.entry(SlotType.IDENTITY, new SlotMeta("身份认证",
                    "登录身份、访问令牌校验与用户上下文解析")),
            Map.entry(SlotType.EXTENSION_SOURCE, new SlotMeta("扩展来源",
                    "插件的发现与加载来源，如本地目录或扩展市场")),
            Map.entry(SlotType.TELEMETRY, new SlotMeta("遥测导出",
                    "导出运行事件、Token 用量与执行指标")),
            Map.entry(SlotType.UI, new SlotMeta("插件 UI 宿主",
                    "承载插件前端页面与 postMessage 消息桥"))));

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
            SlotMeta meta = SLOT_META.getOrDefault(type, new SlotMeta(type.name(), ""));
            out.add(new SlotView(type.name(), meta.label(), meta.description(), current, options));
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
        String previousExtensionId = slotRegistry.activeExtension(type).orElse(null);
        slotRegistry.bind(type, extensionId);
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("slot", type.name());
        before.put("extensionId", previousExtensionId);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("slot", type.name());
        after.put("extensionId", extensionId);
        AuditChanges.record("binding", before, after);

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
