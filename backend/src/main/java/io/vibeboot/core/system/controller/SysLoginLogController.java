package io.vibeboot.core.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.common.PageResult;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.entity.SysLoginLog;
import io.vibeboot.core.system.repository.SysLoginLogRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 系统登录与会话安全日志查询控制器（统一默认每页 10 条，按时间及主键倒序返回专用 VO）。
 */
@RestController
@RequestMapping(value = "/api/system/login-logs", name = "登录日志管理模块")
@RequiredArgsConstructor
@Tag(name = "登录日志", description = "系统登录、退出与强制下线安全日志查询")
public class SysLoginLogController {

    private final SysLoginLogRepository loginLogRepository;

    /**
     * 按时间倒序分页查询登录安全日志，支持按关键字、事件类型、认证状态及日期范围筛选。
     *
     * @param page      页码（从 1 开始）
     * @param size      每页条数（默认 10，上限 100）
     * @param keyword   搜索关键字（匹配用户名、IP、浏览器、操作系统或结果说明）
     * @param status    认证状态（SUCCESS / FAILURE / LOCKED）
     * @param eventType 事件类型（LOGIN / LOGOUT / KICKOUT）
     * @param startDate 开始日期（含）
     * @param endDate   结束日期（含）
     * @return 登录安全日志分页结果
     */
    @GetMapping(name = "分页查询登录日志")
    @SaCheckPermission("system:loginlog:list")
    @Transactional(readOnly = true)
    @Operation(summary = "分页查询登录安全日志")
    public R<PageResult<LoginLogVO>> list(
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_STR) int page,
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_SIZE_STR) int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        Specification<SysLoginLog> spec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (StringUtils.hasText(keyword)) {
                String like = "%" + keyword.trim() + "%";
                preds.add(cb.or(
                        cb.like(root.get("username"), like),
                        cb.like(root.get("ipAddress"), like),
                        cb.like(root.get("message"), like),
                        cb.like(root.get("browser"), like),
                        cb.like(root.get("os"), like)
                ));
            }
            if (StringUtils.hasText(status)) {
                preds.add(cb.equal(root.get("status"), status.trim().toUpperCase(Locale.ROOT)));
            }
            if (StringUtils.hasText(eventType)) {
                preds.add(cb.equal(root.get("eventType"), eventType.trim().toUpperCase(Locale.ROOT)));
            }
            if (startDate != null) {
                preds.add(cb.greaterThanOrEqualTo(root.get("createdAt"), startDate.atStartOfDay()));
            }
            if (endDate != null) {
                preds.add(cb.lessThan(root.get("createdAt"), endDate.plusDays(1).atStartOfDay()));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };
        Page<SysLoginLog> result = loginLogRepository.findAll(
                spec,
                PageConstants.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")))
        );
        return R.ok(PageResult.from(result.map(this::toVO)));
    }

    /**
     * 将登录日志实体转换为脱敏视图对象。
     */
    private LoginLogVO toVO(SysLoginLog log) {
        return new LoginLogVO(
                log.getId(),
                log.getUserId(),
                log.getUsername(),
                log.getEventType(),
                log.getStatus(),
                log.getIpAddress(),
                log.getBrowser(),
                log.getOs(),
                log.getUserAgent(),
                log.getMessage(),
                log.getCreatedAt()
        );
    }

    /** 登录安全日志列表视图对象 */
    public record LoginLogVO(
            Long id,
            Long userId,
            String username,
            String eventType,
            String status,
            String ipAddress,
            String browser,
            String os,
            String userAgent,
            String message,
            LocalDateTime createdAt
    ) {
    }
}
