package io.github.xiaou61.plugento.kernel.api.chat;

import java.util.List;

public record SessionDetail(SessionView session, List<MessageView> messages) {

    public SessionDetail {
        messages = messages == null ? List.of() : List.copyOf(messages);
    }
}
