package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.kernel.api.context.ContextProvider;
import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import io.github.xiaou61.plugento.kernel.persistence.MessageRow;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** 上下文拼装（Step 2：基础规则 + 技能提示 + 附件路径 + 会话历史；工具列表由 Harness 请求携带）。 */
@Component
public class ContextBuilder implements ContextProvider {

    public String systemPrompt() {
        return """
                你是 Plugento 企业 Agent 工作台里的助手。
                用简洁、准确的中文回答；不确定的内容要直接说明，不要编造。
                当需要处理用户上传的文件或生成结果文件时，优先使用提供的工具完成。
                """.strip();
    }

    public String buildSystemPrompt(String skillPrompt, List<String> attachmentLines) {
        return buildSystemPrompt(systemPrompt(), skillPrompt, attachmentLines);
    }

    public String buildSystemPrompt(String basePrompt, String skillPrompt, List<String> attachmentLines) {
        StringBuilder builder = new StringBuilder(
                basePrompt == null || basePrompt.isBlank() ? systemPrompt() : basePrompt);
        if (skillPrompt != null && !skillPrompt.isBlank()) {
            builder.append("\n\n【当前技能】\n").append(skillPrompt.strip());
        }
        if (attachmentLines != null && !attachmentLines.isEmpty()) {
            builder.append("\n\n用户上传的附件（调用工具时使用下面给出的本地路径）：\n");
            for (String line : attachmentLines) {
                builder.append("- ").append(line).append('\n');
            }
        }
        return builder.toString();
    }

    public List<ChatMessage> toChatMessages(List<MessageRow> rows) {
        List<ChatMessage> out = new ArrayList<>(rows.size());
        for (MessageRow row : rows) {
            String role = switch (row.role == null ? "" : row.role.toUpperCase()) {
                case "USER" -> "user";
                case "ASSISTANT" -> "assistant";
                case "SYSTEM" -> "system";
                default -> "user";
            };
            out.add(new ChatMessage(role, row.content == null ? "" : row.content));
        }
        return out;
    }
}
