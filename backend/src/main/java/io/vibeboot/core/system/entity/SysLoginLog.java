package io.vibeboot.core.system.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 系统登录与会话安全日志实体（只追加写入，不支持逻辑删除）。
 */
@Getter
@Setter
@Entity
@Table(name = "sys_login_log")
public class SysLoginLog {

    /** 登录日志主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联用户 ID（账号不存在时为空） */
    @Column(name = "user_id")
    private Long userId;

    /** 尝试登录或退出的用户名 */
    @Column(nullable = false, length = 64)
    private String username;

    /** 事件类型（LOGIN登录 / LOGOUT主动退出 / KICKOUT强制下线） */
    @Column(name = "event_type", nullable = false, length = 24)
    private String eventType = "LOGIN";

    /** 认证结果状态（SUCCESS成功 / FAILURE失败 / LOCKED锁定拦截） */
    @Column(nullable = false, length = 24)
    private String status;

    /** 客户端 IP 地址 */
    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    /** 浏览器类型 */
    @Column(length = 64)
    private String browser;

    /** 操作系统类型 */
    @Column(length = 64)
    private String os;

    /** 原始 User-Agent 请求头 */
    @Column(name = "user_agent", length = 500)
    private String userAgent;

    /** 认证结果或失败原因描述 */
    @Column(length = 255)
    private String message;

    /** 事件发生时间 */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
