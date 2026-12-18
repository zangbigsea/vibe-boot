package io.vibeboot.core.system.audit;

import cn.dev33.satoken.stp.StpUtil;
import io.vibeboot.core.system.entity.SysAuditLog;
import io.vibeboot.core.system.repository.SysAuditLogRepository;
import io.vibeboot.core.system.repository.SysUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;

/**
 * 操作审计日志 AOP 切面，拦截标注 {@link AuditLog} 的方法并持久化执行耗时与状态。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class AuditLogAspect {

    private final SysAuditLogRepository auditLogRepository;
    private final SysUserRepository userRepository;

    /**
     * 环绕增强：记录目标方法执行时长与异常信息，并在 finally 中异步/容错写入日志表。
     *
     * @param pjp      切点连接点
     * @param auditLog 审计日志注解
     * @return 目标方法返回值
     * @throws Throwable 透传业务异常
     */
    @Around("@annotation(auditLog)")
    public Object around(ProceedingJoinPoint pjp, AuditLog auditLog) throws Throwable {
        long start = System.currentTimeMillis();
        int status = 200;
        String errorMsg = null;
        try {
            return pjp.proceed();
        } catch (Throwable ex) {
            status = 500;
            errorMsg = ex.getMessage();
            if (errorMsg != null && errorMsg.length() > 480) {
                errorMsg = errorMsg.substring(0, 480);
            }
            throw ex;
        } finally {
            saveLog(auditLog.value(), status, System.currentTimeMillis() - start, errorMsg);
        }
    }

    /**
     * 组装并持久化单条审计日志记录（记录失败不影响主业务流程）。
     *
     * @param action     操作描述
     * @param status     状态码（200 或 500）
     * @param durationMs 执行耗时（毫秒）
     * @param errorMsg   错误信息
     */
    private void saveLog(String action, int status, long durationMs, String errorMsg) {
        try {
            SysAuditLog entry = new SysAuditLog();
            entry.setAction(action);
            entry.setStatus(status);
            entry.setDurationMs(durationMs);
            entry.setErrorMsg(errorMsg);
            entry.setCreatedAt(LocalDateTime.now());

            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                HttpServletRequest req = attrs.getRequest();
                entry.setHttpMethod(req.getMethod());
                entry.setRequestPath(req.getRequestURI());
            }

            if (StpUtil.isLogin()) {
                long userId = StpUtil.getLoginIdAsLong();
                entry.setUserId(userId);
                userRepository.findById(userId).ifPresent(u -> entry.setUsername(u.getUsername()));
            }
            auditLogRepository.save(entry);
        } catch (Exception e) {
            log.warn("写入审计日志失败: {}", e.getMessage());
        }
    }
}
