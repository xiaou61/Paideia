package io.github.xiaou61.plugento.account.api;

/** 未认证 / 令牌无效 / 口令错误。对外信息不区分具体原因，避免账号枚举。 */
public class UnauthenticatedException extends RuntimeException {

    public UnauthenticatedException(String message) {
        super(message);
    }
}
