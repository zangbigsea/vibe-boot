package io.vibeboot.core.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 系统全局错误码枚举，同时映射 HTTP 状态码与默认排障建议。
 */
@Getter
public enum ErrorCode {

    /** 请求参数校验不通过或格式错误 */
    BAD_REQUEST(40001, HttpStatus.BAD_REQUEST, "请检查请求参数格式和必填项"),
    /** 未登录或登录令牌已失效 */
    UNAUTHORIZED(40100, HttpStatus.UNAUTHORIZED, "登录状态已失效，请重新登录"),
    /** 已登录但缺少对应菜单、接口或数据范围权限 */
    FORBIDDEN(40300, HttpStatus.FORBIDDEN, "当前账号缺少该操作或数据范围的权限"),
    /** 请求的资源不存在或已被逻辑删除 */
    NOT_FOUND(40400, HttpStatus.NOT_FOUND, "目标记录不存在或已被删除"),
    /** 唯一键冲突或业务状态不允许当前操作 */
    CONFLICT(40900, HttpStatus.CONFLICT, "存在重复数据或状态冲突"),
    /** 未预期的服务端异常 */
    INTERNAL_ERROR(50000, HttpStatus.INTERNAL_SERVER_ERROR, "服务端发生未预期错误，请查看后端控制台日志");

    private final int code;
    private final HttpStatus httpStatus;
    private final String hint;

    /**
     * 构造错误码枚举项。
     *
     * @param code       业务错误码
     * @param httpStatus 对应的 HTTP 状态码
     * @param hint       默认排障提示
     */
    ErrorCode(int code, HttpStatus httpStatus, String hint) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.hint = hint;
    }
}
