package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.common.util.AuditChanges;
import io.github.xiaou61.plugento.kernel.api.admin.SkillAdminApi;
import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import io.github.xiaou61.plugento.kernel.extension.ExtensionManager;
import io.github.xiaou61.plugento.kernel.persistence.SkillMapper;
import io.github.xiaou61.plugento.kernel.persistence.SkillRow;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SkillAdminService implements SkillAdminApi {

    private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]*$");

    private record TemplateDef(String key, String name, String description, String promptMd) {}

    private static final List<TemplateDef> TEMPLATES = List.of(
            new TemplateDef("meeting-minutes", "会议纪要整理",
                    "把零散会议记录整理为议题、结论、待办与负责人",
                    "请将以下会议记录整理为结构化纪要：按「议题 / 结论 / 待办事项 / 负责人 / 截止时间」分段输出；"
                            + "未明确的信息标注「待确认」，不要自行编造。"),
            new TemplateDef("weekly-report", "周报生成",
                    "根据本周工作要点生成结构化周报",
                    "请根据用户提供的工作要点生成周报，分为「本周完成 / 关键进展 / 问题与风险 / 下周计划」四部分，"
                            + "语言简洁、结果可量化。"),
            new TemplateDef("data-cleaning", "表格数据清洗",
                    "指导清洗表格中的空值、重复值与格式问题",
                    "处理表格类任务时，先检查列结构与数据质量问题（空值、重复、格式不一致、异常值），"
                            + "再输出清洗方案并确认后再写入结果文件。"),
            new TemplateDef("email-polish", "商务邮件润色",
                    "将草稿润色为专业、简洁的商务邮件",
                    "请把用户提供的邮件草稿润色为专业简洁的商务邮件，保留事实信息，不得新增承诺；"
                            + "输出主题、正文、结尾三部分。"),
            new TemplateDef("contract-review", "合同要点审阅",
                    "提取合同关键条款、风险点与待确认事项",
                    "请审阅合同文本，提取主体、金额、期限、违约责任、付款方式等关键条款，"
                            + "列出潜在风险与需要法务确认的事项，不提供法律结论性保证。"));

    private final SkillMapper mapper;
    private final ExtensionManager extensionManager;

    public SkillAdminService(SkillMapper mapper, ExtensionManager extensionManager) {
        this.mapper = mapper;
        this.extensionManager = extensionManager;
    }

    @Override
    public PageResult<SkillAdminView> list(long workspaceId, PageQuery query) {
        List<SkillAdminView> all = new ArrayList<>();
        for (ExtensionManager.PluginSkill skill : extensionManager.skills()) {
            all.add(new SkillAdminView(null, skill.key(), skill.name(), skill.description(),
                    skill.prompt(), true, true, null));
        }
        for (SkillRow row : mapper.listByWorkspace(workspaceId)) {
            boolean duplicate = all.stream().anyMatch(view -> view.key().equals(row.skillKey));
            if (!duplicate) {
                all.add(toView(row));
            }
        }
        return PageResult.slice(all, query);
    }

    @Override
    public List<SkillTemplate> templates(long workspaceId) {
        List<SkillTemplate> out = new ArrayList<>();
        for (TemplateDef template : TEMPLATES) {
            boolean installed = extensionManager.findSkill(template.key()).isPresent()
                    || mapper.findByKey(workspaceId, template.key()).isPresent();
            out.add(new SkillTemplate(template.key(), template.name(), template.description(),
                    template.promptMd(), installed));
        }
        return out;
    }

    @Override
    @Transactional
    public SkillAdminView installTemplate(long workspaceId, String key) {
        TemplateDef template = TEMPLATES.stream()
                .filter(item -> item.key().equals(key))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("技能模板不存在：" + key));
        if (extensionManager.findSkill(key).isPresent() || mapper.findByKey(workspaceId, key).isPresent()) {
            throw new IllegalArgumentException("技能已存在：" + key);
        }
        SkillRow row = new SkillRow();
        row.workspaceId = workspaceId;
        row.skillKey = template.key();
        row.name = template.name();
        row.description = template.description();
        row.promptMd = template.promptMd();
        row.enabled = true;
        row.createdAt = Instant.now();
        mapper.insert(row);
        AuditChanges.record(null, snapshot(row));
        return toView(row);
    }

    @Override
    @Transactional
    public SkillAdminView create(long workspaceId, SkillAdminInput input) {
        if (input == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        String key = input.key() == null ? "" : input.key().trim();
        String name = input.name() == null ? "" : input.name().trim();
        String prompt = input.promptMd() == null ? "" : input.promptMd();
        if (!KEY_PATTERN.matcher(key).matches()) {
            throw new IllegalArgumentException("技能 Key 只能由小写字母、数字和连字符组成");
        }
        if (name.isBlank()) {
            throw new IllegalArgumentException("技能名称不能为空");
        }
        if (prompt.isBlank()) {
            throw new IllegalArgumentException("技能提示词不能为空");
        }
        if (extensionManager.findSkill(key).isPresent()) {
            throw new IllegalArgumentException("插件已提供同名技能：" + key);
        }
        if (mapper.findByKey(workspaceId, key).isPresent()) {
            throw new IllegalArgumentException("技能 Key 已存在：" + key);
        }
        SkillRow row = new SkillRow();
        row.workspaceId = workspaceId;
        row.skillKey = key;
        row.name = name;
        row.description = input.description() == null ? "" : input.description().trim();
        row.promptMd = prompt;
        row.enabled = input.enabled() == null || input.enabled();
        row.createdAt = Instant.now();
        try {
            mapper.insert(row);
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException("技能 Key 已存在：" + key);
        }
        AuditChanges.record(null, snapshot(row));
        return toView(row);
    }

    @Override
    @Transactional
    public SkillAdminView update(long workspaceId, long id, SkillAdminInput input) {
        SkillRow row = mapper.findById(id, workspaceId)
                .orElseThrow(() -> new NotFoundException("技能不存在"));
        Map<String, Object> before = snapshot(row);
        if (input == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        if (input.key() != null && !input.key().isBlank() && !input.key().trim().equals(row.skillKey)) {
            String key = input.key().trim();
            if (!KEY_PATTERN.matcher(key).matches()) {
                throw new IllegalArgumentException("技能 Key 只能由小写字母、数字和连字符组成");
            }
            if (extensionManager.findSkill(key).isPresent() || mapper.findByKey(workspaceId, key).isPresent()) {
                throw new IllegalArgumentException("技能 Key 已存在：" + key);
            }
            row.skillKey = key;
        }
        if (input.name() != null && !input.name().isBlank()) {
            row.name = input.name().trim();
        }
        if (input.description() != null) {
            row.description = input.description().trim();
        }
        if (input.promptMd() != null && !input.promptMd().isBlank()) {
            row.promptMd = input.promptMd();
        }
        if (input.enabled() != null) {
            row.enabled = input.enabled();
        }
        try {
            mapper.update(row);
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException("技能 Key 已存在：" + row.skillKey);
        }
        AuditChanges.record(before, snapshot(row));
        return toView(row);
    }

    @Override
    @Transactional
    public void delete(long workspaceId, long id) {
        SkillRow row = mapper.findById(id, workspaceId)
                .orElseThrow(() -> new NotFoundException("技能不存在"));
        Map<String, Object> before = snapshot(row);
        if (mapper.delete(id, workspaceId) == 0) {
            throw new NotFoundException("技能不存在");
        }
        AuditChanges.record(before, null);
    }

    private static Map<String, Object> snapshot(SkillRow row) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("key", row.skillKey);
        map.put("name", row.name);
        map.put("description", row.description);
        map.put("promptMd", row.promptMd);
        map.put("enabled", Boolean.TRUE.equals(row.enabled));
        return map;
    }

    private static SkillAdminView toView(SkillRow row) {
        return new SkillAdminView(row.id, row.skillKey, row.name,
                row.description == null ? "" : row.description, row.promptMd,
                row.enabled == null || row.enabled, false, row.createdAt);
    }
}
