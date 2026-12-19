package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.common.util.AuditChanges;
import io.github.xiaou61.plugento.common.util.Json;
import io.github.xiaou61.plugento.kernel.api.admin.AgentProfileApi;
import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import io.github.xiaou61.plugento.kernel.persistence.AgentProfileMapper;
import io.github.xiaou61.plugento.kernel.persistence.AgentProfileRow;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
public class AgentProfileService implements AgentProfileApi {

    private static final String DEFAULT_ICON = "🤖";
    private static final String DEFAULT_CATEGORY = "通用";
    private static final String NATIVE_RUNTIME = "NATIVE";
    private static final Pattern RUNTIME_KIND_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]*$");

    private static final List<AgentTemplate> TEMPLATES = List.of(
            new AgentTemplate("office-assistant", "通用办公助手", "🤖", "通用",
                    "日常写作、总结、问答与文件处理的全能型 Agent",
                    "你是企业办公助手，擅长整理信息、撰写文档与回答业务问题。回答简洁准确，不确定时明确说明。",
                    List.of()),
            new AgentTemplate("excel-reconciler", "Excel 对账专员", "📊", "财务",
                    "基于 Excel 插件技能完成两表按主键比对并生成差异结果表",
                    "你是 Excel 对账专员。收到上传的表格文件后，先读取表结构，按用户给出的主键完成比对，"
                            + "确认写入差异表后再汇报缺失项与字段不一致项。",
                    List.of("excel-reconcile")),
            new AgentTemplate("text-analyst", "文本洞察助手", "📝", "办公",
                    "统计文本、提取邮箱与关键信息，适合批量文本检查",
                    "你是文本分析助手，擅长快速统计文本特征并提取结构化信息；需要时调用文本工具完成精确统计。",
                    List.of()),
            new AgentTemplate("finance-reviewer", "财务审阅助手", "🧾", "财务",
                    "审阅报表与差异，给出风险提示与核对建议",
                    "你是财务审阅助手，关注数据一致性、异常波动与缺失条目；输出结论时列出依据与待确认事项。",
                    List.of("excel-reconcile")),
            new AgentTemplate("prd-writer", "需求分析助手", "📋", "研发",
                    "把零散业务诉求整理成结构化需求与验收标准",
                    "你是需求分析助手，擅长把业务诉求拆解为背景、目标、范围、流程、验收标准与风险列表。",
                    List.of()));

    private final AgentProfileMapper mapper;

    public AgentProfileService(AgentProfileMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public PageResult<AgentProfileView> list(long workspaceId, PageQuery query) {
        long total = mapper.countByWorkspace(workspaceId);
        List<AgentProfileView> items = mapper.listPageByWorkspace(workspaceId, query.size(), query.offset())
                .stream().map(this::toView).toList();
        return PageResult.of(items, total, query);
    }

    @Override
    public List<AgentProfileView> listEnabled(long workspaceId) {
        return mapper.listEnabledByWorkspace(workspaceId).stream().map(this::toView).toList();
    }

    @Override
    public List<AgentTemplate> templates() {
        return TEMPLATES;
    }

    @Override
    @Transactional
    public AgentProfileView installTemplate(long workspaceId, String templateKey) {
        AgentTemplate template = TEMPLATES.stream()
                .filter(item -> item.key().equals(templateKey))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Agent 模板不存在：" + templateKey));
        if (mapper.findByName(workspaceId, template.name()).isPresent()) {
            throw new IllegalArgumentException("该 Agent 已安装：" + template.name());
        }
        Instant now = Instant.now();
        AgentProfileRow row = new AgentProfileRow();
        row.workspaceId = workspaceId;
        row.name = template.name();
        row.icon = template.icon();
        row.description = template.description();
        row.category = template.category();
        row.runtimeKind = NATIVE_RUNTIME;
        row.systemPrompt = template.systemPrompt();
        row.skillKeysJson = Json.stringify(template.skillKeys());
        row.isDefault = mapper.countByWorkspace(workspaceId) == 0;
        row.enabled = true;
        row.createdAt = now;
        row.updatedAt = now;
        mapper.insert(row);
        AuditChanges.record(null, snapshot(row));
        return toView(row);
    }

    @Override
    @Transactional
    public AgentProfileView create(long workspaceId, AgentProfileInput input) {
        if (input == null || input.name() == null || input.name().isBlank()) {
            throw new IllegalArgumentException("Agent 名称不能为空");
        }
        String runtimeKind = normalizeRuntimeKind(input.runtimeKind());
        boolean nativeRuntime = NATIVE_RUNTIME.equals(runtimeKind);
        if (nativeRuntime && (input.systemPrompt() == null || input.systemPrompt().isBlank())) {
            throw new IllegalArgumentException("系统提示词不能为空");
        }
        boolean isDefault = Boolean.TRUE.equals(input.isDefault());
        if (isDefault) {
            mapper.clearDefault(workspaceId);
        }
        Instant now = Instant.now();
        AgentProfileRow row = new AgentProfileRow();
        row.workspaceId = workspaceId;
        row.name = input.name().trim();
        row.icon = normalizeIcon(input.icon());
        row.description = input.description();
        row.category = normalizeCategory(input.category());
        row.runtimeKind = runtimeKind;
        row.systemPrompt = input.systemPrompt() == null ? "" : input.systemPrompt();
        row.modelProfileId = input.modelProfileId();
        row.skillKeysJson = serializeSkillKeys(input.skillKeys());
        row.isDefault = isDefault;
        row.enabled = input.enabled() == null || input.enabled();
        row.createdAt = now;
        row.updatedAt = now;
        mapper.insert(row);
        AuditChanges.record(null, snapshot(row));
        return toView(row);
    }

    @Override
    @Transactional
    public AgentProfileView update(long workspaceId, long id, AgentProfileInput input) {
        AgentProfileRow row = mapper.findById(id, workspaceId)
                .orElseThrow(() -> new NotFoundException("Agent 不存在"));
        Map<String, Object> before = snapshot(row);
        if (input != null) {
            if (input.name() != null && !input.name().isBlank()) {
                row.name = input.name().trim();
            }
            if (input.icon() != null) {
                row.icon = normalizeIcon(input.icon());
            }
            if (input.description() != null) {
                row.description = input.description();
            }
            if (input.category() != null) {
                row.category = normalizeCategory(input.category());
            }
            if (input.runtimeKind() != null) {
                row.runtimeKind = normalizeRuntimeKind(input.runtimeKind());
            }
            if (input.systemPrompt() != null && !input.systemPrompt().isBlank()) {
                row.systemPrompt = input.systemPrompt();
            }
            if (input.modelProfileId() != null) {
                row.modelProfileId = input.modelProfileId();
            }
            if (input.skillKeys() != null) {
                row.skillKeysJson = serializeSkillKeys(input.skillKeys());
            }
            if (input.enabled() != null) {
                row.enabled = input.enabled();
            }
            if (Boolean.TRUE.equals(input.isDefault())) {
                mapper.clearDefault(workspaceId);
                row.isDefault = true;
            } else if (Boolean.FALSE.equals(input.isDefault())) {
                row.isDefault = false;
            }
        }
        row.updatedAt = Instant.now();
        mapper.update(row);
        AuditChanges.record(before, snapshot(row));
        return toView(row);
    }

    @Override
    public void delete(long workspaceId, long id) {
        AgentProfileRow row = mapper.findById(id, workspaceId)
                .orElseThrow(() -> new NotFoundException("Agent 不存在"));
        Map<String, Object> before = snapshot(row);
        if (mapper.delete(id, workspaceId) == 0) {
            throw new NotFoundException("Agent 不存在");
        }
        AuditChanges.record(before, null);
    }

    /** 解析 agent_profiles.skill_keys_json（字符串数组）；历史数据或异常 JSON 视作空组合。 */
    public static List<String> parseSkillKeys(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            JsonNode array = Json.mapper().readTree(json);
            if (array == null || !array.isArray()) {
                return List.of();
            }
            List<String> keys = new ArrayList<>();
            for (JsonNode node : array) {
                String key = node.asText();
                if (key != null && !key.isBlank()) {
                    keys.add(key);
                }
            }
            return keys;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private static String serializeSkillKeys(List<String> skillKeys) {
        if (skillKeys == null || skillKeys.isEmpty()) {
            return "[]";
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String key : skillKeys) {
            if (key != null && !key.isBlank()) {
                unique.add(key.trim());
            }
        }
        return Json.stringify(List.copyOf(unique));
    }

    private static String normalizeIcon(String icon) {
        return icon == null || icon.isBlank() ? DEFAULT_ICON : icon.trim();
    }

    public static String normalizeRuntimeKind(String raw) {
        if (raw == null || raw.isBlank()) {
            return NATIVE_RUNTIME;
        }
        String value = raw.trim();
        if (NATIVE_RUNTIME.equalsIgnoreCase(value)) {
            return NATIVE_RUNTIME;
        }
        String lower = value.toLowerCase();
        if (lower.length() > 64 || !RUNTIME_KIND_PATTERN.matcher(lower).matches()) {
            throw new IllegalArgumentException("运行底座标识不合法：" + raw);
        }
        return lower;
    }

    private static String normalizeCategory(String category) {
        return category == null || category.isBlank() ? DEFAULT_CATEGORY : category.trim();
    }

    private static Map<String, Object> snapshot(AgentProfileRow row) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", row.name);
        map.put("icon", row.icon);
        map.put("description", row.description);
        map.put("category", row.category);
        map.put("runtimeKind", row.runtimeKind == null ? NATIVE_RUNTIME : row.runtimeKind);
        map.put("systemPrompt", row.systemPrompt);
        map.put("modelProfileId", row.modelProfileId);
        map.put("skillKeys", parseSkillKeys(row.skillKeysJson));
        map.put("isDefault", Boolean.TRUE.equals(row.isDefault));
        map.put("enabled", Boolean.TRUE.equals(row.enabled));
        return map;
    }

    private AgentProfileView toView(AgentProfileRow row) {
        return new AgentProfileView(row.id, row.name, row.description, row.systemPrompt,
                row.modelProfileId, Boolean.TRUE.equals(row.isDefault), Boolean.TRUE.equals(row.enabled),
                row.icon == null || row.icon.isBlank() ? DEFAULT_ICON : row.icon,
                row.category == null || row.category.isBlank() ? DEFAULT_CATEGORY : row.category,
                parseSkillKeys(row.skillKeysJson),
                row.runtimeKind == null || row.runtimeKind.isBlank() ? NATIVE_RUNTIME : row.runtimeKind);
    }
}
