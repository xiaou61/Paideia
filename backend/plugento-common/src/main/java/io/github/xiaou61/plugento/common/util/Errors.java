package io.github.xiaou61.plugento.common.util;

public final class Errors {

    private Errors() {}

    /** 异常的可读消息：没有消息时退回异常类名。 */
    public static String message(Throwable error) {
        if (error == null) {
            return "未知错误";
        }
        String message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
    }

    public static String message(Throwable error, int maxLength) {
        return Texts.truncate(message(error), maxLength);
    }
}
