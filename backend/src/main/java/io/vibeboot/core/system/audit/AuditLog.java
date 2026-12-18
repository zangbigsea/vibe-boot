package io.vibeboot.core.system.audit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作审计日志注解，标注在写操作控制器方法上以自动记录用户操作轨迹。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuditLog {
    /**
     * 业务操作描述文本（例如“新增示例订单”）。
     *
     * @return 操作名称
     */
    String value();
}
