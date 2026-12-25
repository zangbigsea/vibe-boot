package io.vibeboot.core.common;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

/**
 * 全局异常统一处理器，将各类框架与业务异常规范化为 {@link R} 格式返回。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 处理业务异常。
     *
     * @param ex 业务异常
     * @return 标准错误响应
     */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<R<Void>> handleBiz(BizException ex) {
        return ResponseEntity
                .status(ex.getErrorCode().getHttpStatus())
                .body(R.fail(ex.getErrorCode(), ex.getMessage(), ex.getHint()));
    }

    /**
     * 处理 Sa-Token 未登录异常（返回 401）。
     *
     * @param ex 未登录异常
     * @return 401 错误响应
     */
    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<R<Void>> handleNotLogin(NotLoginException ex) {
        String message = switch (ex.getType()) {
            case NotLoginException.KICK_OUT -> "您的会话已被管理员强制下线，请重新登录";
            case NotLoginException.BE_REPLACED -> "您的账号已在其他终端登录，请重新登录";
            case NotLoginException.TOKEN_TIMEOUT -> "登录凭证已过期，请重新登录";
            default -> "未登录或登录已过期";
        };
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(R.fail(ErrorCode.UNAUTHORIZED, message, ex.getMessage()));
    }

    /**
     * 处理 Sa-Token 权限不足或角色不匹配异常（返回 403）。
     *
     * @param ex 权限校验异常
     * @return 403 错误响应
     */
    @ExceptionHandler({NotPermissionException.class, NotRoleException.class})
    public ResponseEntity<R<Void>> handleForbidden(Exception ex) {
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(R.fail(ErrorCode.FORBIDDEN, "无权限执行该操作", ex.getMessage()));
    }

    /**
     * 处理请求体 Bean Validation 校验异常。
     *
     * @param ex 参数校验异常
     * @return 400 错误响应
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<R<Void>> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(this::formatFieldError)
                .collect(Collectors.joining("; "));
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(R.fail(ErrorCode.BAD_REQUEST, detail.isEmpty() ? "参数校验失败" : detail));
    }

    /**
     * 处理单个路径/查询参数约束校验异常。
     *
     * @param ex 约束异常
     * @return 400 错误响应
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<R<Void>> handleConstraintViolation(ConstraintViolationException ex) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(R.fail(ErrorCode.BAD_REQUEST, ex.getMessage()));
    }

    /**
     * 处理请求体 JSON 反序列化异常。
     *
     * @param ex 请求体不可读异常
     * @return 400 错误响应
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<R<Void>> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(R.fail(ErrorCode.BAD_REQUEST, "请求体 JSON 格式错误", ex.getMostSpecificCause().getMessage()));
    }

    /**
     * 处理数据库唯一索引或外键完整性冲突异常。
     *
     * @param ex 数据完整性异常
     * @return 409 冲突响应
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<R<Void>> handleDataIntegrity(DataIntegrityViolationException ex) {
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(R.fail(ErrorCode.CONFLICT, "数据冲突（可能存在重复唯一键或关联约束）"));
    }

    /**
     * 兜底处理未捕获的系统异常。
     *
     * @param ex 未知异常
     * @return 500 错误响应
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<R<Void>> handleOther(Exception ex) {
        log.error("未处理的系统异常", ex);
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(R.fail(ErrorCode.INTERNAL_ERROR, "系统内部异常", ex.getMessage()));
    }

    /**
     * 格式化字段校验错误信息。
     *
     * @param err 字段错误对象
     * @return 格式化后的错误文本
     */
    private String formatFieldError(FieldError err) {
        return err.getField() + ": " + err.getDefaultMessage();
    }
}
