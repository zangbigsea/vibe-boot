package io.vibeboot.core.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.common.PageResult;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.entity.SysAuditLog;
import io.vibeboot.core.system.repository.SysAuditLogRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 系统操作审计日志查询控制器（统一默认每页 10 条，按时间及主键倒序返回专用 VO）。
 */
@RestController
@RequestMapping(value = "/api/system/audit-logs", name = "操作审计日志模块")
@RequiredArgsConstructor
@Tag(name = "审计日志", description = "系统操作审计日志分页查询")
public class SysAuditLogController {

    private final SysAuditLogRepository auditLogRepository;

    /**
     * 按操作时间倒序分页查询操作审计日志，支持按操作人、动作或请求路径关键字模糊筛选。
     *
     * @param page    页码（从 1 开始）
     * @param size    每页条数（默认 10，上限 100）
     * @param keyword 搜索关键字
     * @return 审计日志分页视图结果
     */
    @GetMapping(name = "分页查询审计日志")
    @SaCheckPermission("system:audit:list")
    @Operation(summary = "分页查询审计日志")
    public R<PageResult<AuditLogVO>> list(
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_STR) int page,
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_SIZE_STR) int size,
            @RequestParam(required = false) String keyword
    ) {
        Specification<SysAuditLog> spec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (StringUtils.hasText(keyword)) {
                String like = "%" + keyword.trim() + "%";
                preds.add(cb.or(
                        cb.like(root.get("username"), like),
                        cb.like(root.get("action"), like),
                        cb.like(root.get("requestPath"), like)
                ));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };
        Page<SysAuditLog> result = auditLogRepository.findAll(
                spec,
                PageConstants.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")))
        );
        return R.ok(PageResult.from(result.map(this::toVO)));
    }

    /**
     * 将审计日志实体转换为视图对象。
     */
    private AuditLogVO toVO(SysAuditLog log) {
        return new AuditLogVO(
                log.getId(),
                log.getUserId(),
                log.getUsername(),
                log.getAction(),
                log.getHttpMethod(),
                log.getRequestPath(),
                log.getStatus(),
                log.getDurationMs(),
                log.getErrorMsg(),
                log.getCreatedAt()
        );
    }

    /** 审计日志列表视图对象 */
    public record AuditLogVO(
            Long id,
            Long userId,
            String username,
            String action,
            String httpMethod,
            String requestPath,
            Integer status,
            Long durationMs,
            String errorMsg,
            LocalDateTime createdAt
    ) {
    }
}
