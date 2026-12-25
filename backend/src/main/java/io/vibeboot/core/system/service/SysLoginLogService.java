package io.vibeboot.core.system.service;

import io.vibeboot.core.auth.ClientRequestInfo;
import io.vibeboot.core.system.entity.SysLoginLog;
import io.vibeboot.core.system.repository.SysLoginLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 系统登录与会话安全日志记录服务：
 * 以独立新事务（REQUIRES_NEW）持久化登录成功、失败、锁定拦截、主动退出及管理员强制下线记录。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysLoginLogService {

    /** 事件类型：登录 */
    public static final String EVENT_LOGIN = "LOGIN";
    /** 事件类型：主动退出 */
    public static final String EVENT_LOGOUT = "LOGOUT";
    /** 事件类型：管理员强制下线 */
    public static final String EVENT_KICKOUT = "KICKOUT";

    /** 状态：成功 */
    public static final String STATUS_SUCCESS = "SUCCESS";
    /** 状态：失败 */
    public static final String STATUS_FAILURE = "FAILURE";
    /** 状态：锁定拦截 */
    public static final String STATUS_LOCKED = "LOCKED";

    private final SysLoginLogRepository loginLogRepository;

    /**
     * 持久化单条登录或会话安全日志（异常兜底记录告警，不中断主认证流程）。
     *
     * @param userId     关联用户 ID（可为空）
     * @param username   目标用户名
     * @param eventType  事件类型（LOGIN / LOGOUT / KICKOUT）
     * @param status     结果状态（SUCCESS / FAILURE / LOCKED）
     * @param clientInfo 客户端请求环境信息
     * @param message    结果或失败原因描述
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(
            Long userId,
            String username,
            String eventType,
            String status,
            ClientRequestInfo clientInfo,
            String message
    ) {
        try {
            SysLoginLog entry = new SysLoginLog();
            entry.setUserId(userId);
            String safeUser = (username == null || username.isBlank()) ? "unknown" : username.trim();
            entry.setUsername(truncate(safeUser, 64));
            entry.setEventType(truncate(eventType != null ? eventType : EVENT_LOGIN, 24));
            entry.setStatus(truncate(status != null ? status : STATUS_FAILURE, 24));
            if (clientInfo != null) {
                entry.setIpAddress(truncate(clientInfo.ipAddress(), 64));
                entry.setBrowser(truncate(clientInfo.browser(), 64));
                entry.setOs(truncate(clientInfo.os(), 64));
                entry.setUserAgent(truncate(clientInfo.userAgent(), 500));
            }
            entry.setMessage(truncate(message, 255));
            entry.setCreatedAt(LocalDateTime.now());
            loginLogRepository.save(entry);
        } catch (Exception e) {
            log.warn("写入登录安全日志失败: {}", e.getMessage());
        }
    }

    private String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }
}
