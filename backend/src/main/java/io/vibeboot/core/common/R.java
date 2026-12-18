package io.vibeboot.core.common;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 统一接口响应包装类，所有后端接口必须返回此类（文件下载除外）。
 *
 * @param <T> 响应业务数据类型
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "统一接口响应包装")
public class R<T> {

    @Schema(description = "业务状态码（0表示成功）", example = "0")
    private int code;

    @Schema(description = "提示信息", example = "ok")
    private String message;

    @Schema(description = "排障建议（发生异常时辅助定位问题）")
    private String hint;

    @Schema(description = "响应业务数据")
    private T data;

    @Schema(description = "响应时间戳（毫秒）")
    private long timestamp;

    /**
     * 返回无数据载荷的成功响应。
     *
     * @param <T> 数据类型
     * @return 成功响应对象
     */
    public static <T> R<T> ok() {
        return new R<>(0, "ok", null, null, System.currentTimeMillis());
    }

    /**
     * 返回携带业务数据的成功响应。
     *
     * @param data 业务数据
     * @param <T>  数据类型
     * @return 成功响应对象
     */
    public static <T> R<T> ok(T data) {
        return new R<>(0, "ok", null, data, System.currentTimeMillis());
    }

    /**
     * 返回使用默认排障提示的失败响应。
     *
     * @param errorCode 错误码枚举
     * @param message   错误描述
     * @param <T>       数据类型
     * @return 失败响应对象
     */
    public static <T> R<T> fail(ErrorCode errorCode, String message) {
        return new R<>(errorCode.getCode(), message, errorCode.getHint(), null, System.currentTimeMillis());
    }

    /**
     * 返回带自定义排障提示的失败响应。
     *
     * @param errorCode 错误码枚举
     * @param message   错误描述
     * @param hint      自定义排障建议
     * @param <T>       数据类型
     * @return 失败响应对象
     */
    public static <T> R<T> fail(ErrorCode errorCode, String message, String hint) {
        return new R<>(errorCode.getCode(), message, hint != null ? hint : errorCode.getHint(), null, System.currentTimeMillis());
    }
}
