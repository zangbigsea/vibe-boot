package io.vibeboot.core.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.common.PageResult;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.entity.SysAuditLog;
import io.vibeboot.core.system.repository.SysAuditLogRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * 系统操作审计日志查询控制器。
 */
@RestController
@RequestMapping("/api/system/audit-logs")
@RequiredArgsConstructor
@Tag(name = "审计日志", description = "系统操作审计日志分页查询")
public class SysAuditLogController {

    private final SysAuditLogRepository auditLogRepository;

    /**
     * 按时间倒序分页查询操作审计日志，支持按操作人、动作或请求路径关键字模糊筛选。
     *
     * @param page    页码（从 1 开始）
     * @param size    每页条数
     * @param keyword 搜索关键字
     * @return 审计日志分页结果
     */
    @GetMapping
    @SaCheckPermission("system:audit:list")
    @Operation(summary = "分页查询审计日志")
    public R<PageResult<SysAuditLog>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "15") int size,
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
                PageRequest.of(Math.max(page - 1, 0), Math.min(size, 100), Sort.by(Sort.Direction.DESC, "id"))
        );
        return R.ok(PageResult.from(result));
    }
}
