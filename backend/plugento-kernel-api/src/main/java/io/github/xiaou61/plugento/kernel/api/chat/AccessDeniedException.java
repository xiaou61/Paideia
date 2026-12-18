package io.github.xiaou61.plugento.kernel.api.chat;

/** 无权限访问该资源。 */
public class AccessDeniedException extends RuntimeException {

    public AccessDeniedException(String message) {
        super(message);
    }
}
