package io.vibeboot.core.common;

import lombok.Getter;

/**
 * 通用业务异常，由 {@link GlobalExceptionHandler} 统一拦截并转换为标准 {@link R} 响应。
 */
@Getter
public class BizException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String hint;

    /**
     * 使用默认排障提示构造业务异常。
     *
     * @param errorCode 错误码枚举
     * @param message   面向用户的错误说明
     */
    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.hint = errorCode.getHint();
    }

    /**
     * 使用自定义排障提示构造业务异常。
     *
     * @param errorCode 错误码枚举
     * @param message   面向用户的错误说明
     * @param hint      排障建议
     */
    public BizException(ErrorCode errorCode, String message, String hint) {
        super(message);
        this.errorCode = errorCode;
        this.hint = hint;
    }
}
