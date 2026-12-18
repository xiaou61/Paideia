package io.github.xiaou61.plugento.kernel.api.context;

import java.util.List;

/** 上下文编排槽位契约：默认实现提供基础系统提示词、技能提示与附件路径拼装，可替换为企业自有规则。 */
public interface ContextProvider {

    String systemPrompt();

    String buildSystemPrompt(String basePrompt, String skillPrompt, List<String> attachmentLines);
}
