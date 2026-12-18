package io.github.xiaou61.plugento.kernel.api.chat;

/** 资源不存在（或不属于当前用户 / 工作区，统一按不存在对外呈现）。 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
