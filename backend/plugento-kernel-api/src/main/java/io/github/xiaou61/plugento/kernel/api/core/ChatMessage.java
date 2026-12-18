package io.github.xiaou61.plugento.kernel.api.core;

/** 会话消息。role 约定：system / user / assistant / tool。 */
public record ChatMessage(String role, String content) {}
