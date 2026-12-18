package io.github.xiaou61.plugento.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 标注在写操作 Controller 方法上，由 AuditLogInterceptor 统一记录操作日志。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuditAction {

    /** 机器可读动作编码，如 extension.update / member.create。 */
    String action();

    /** 面向管理员的中文操作描述。 */
    String description();

    /** 目标资源类型，如 extension / member / run。 */
    String targetType() default "";
}
