package io.vibeboot.core.system.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 系统操作审计日志实体（只追加写入，不支持逻辑删除）。
 */
@Getter
@Setter
@Entity
@Table(name = "sys_audit_log")
public class SysAuditLog {

    /** 日志主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 操作人用户 ID */
    @Column(name = "user_id")
    private Long userId;

    /** 操作人用户名 */
    @Column(length = 64)
    private String username;

    /** 业务操作描述 */
    @Column(nullable = false, length = 128)
    private String action;

    /** HTTP 请求方法 */
    @Column(name = "http_method", length = 16)
    private String httpMethod;

    /** 请求 URI 路径 */
    @Column(name = "request_path", length = 255)
    private String requestPath;

    /** 执行状态码（200 成功 / 500 失败） */
    @Column(nullable = false)
    private Integer status = 200;

    /** 方法执行耗时（毫秒） */
    @Column(name = "duration_ms", nullable = false)
    private Long durationMs = 0L;

    /** 异常错误信息 */
    @Column(name = "error_msg", length = 500)
    private String errorMsg;

    /** 日志记录时间 */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
