package io.github.xiaou61.plugento.kernel.application;

import io.github.xiaou61.plugento.kernel.api.core.ChatMessage;
import io.github.xiaou61.plugento.kernel.persistence.MessageRow;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** 上下文拼装（Step 1 最小版：基础规则 + 会话历史；助手/技能/工具在后续步骤加入）。 */
@Component
public class ContextBuilder {

    public String systemPrompt() {
        return """
                你是 Plugento 企业 Agent 工作台里的助手。
                用简洁、准确的中文回答；不确定的内容要直接说明，不要编造。
                """.strip();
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
