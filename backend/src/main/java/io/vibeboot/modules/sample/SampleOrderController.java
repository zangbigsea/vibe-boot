package io.vibeboot.modules.sample;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.auth.CurrentUser;
import io.vibeboot.core.auth.CurrentUserService;
import io.vibeboot.core.auth.DataScopeSpecs;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.PageResult;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.audit.AuditLog;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

/**
 * 示例销售订单业务控制器（黄金垂直切片范例）：
 * 演示标准 CRUD、权限注解 {@code @SaCheckPermission}、行级数据权限过滤与审计日志接入。
 */
@RestController
@RequestMapping("/api/sample/orders")
@RequiredArgsConstructor
@Tag(name = "示例订单管理", description = "黄金垂直切片范例：销售订单增删改查")
public class SampleOrderController {

    private final SampleOrderRepository repository;
    private final DataScopeSpecs dataScopeSpecs;
    private final CurrentUserService currentUserService;

    /**
     * 分页查询销售订单列表（自动叠加当前用户的行级数据权限）。
     *
     * @param page    页码（从 1 开始）
     * @param size    每页条数
     * @param keyword 订单编号或客户名称关键字
     * @param status  订单状态筛选
     * @param region  所属大区筛选
     * @return 订单分页结果
     */
    @GetMapping
    @SaCheckPermission("sample:order:list")
    @Operation(summary = "分页查询示例订单列表（自动过滤数据权限）")
    public R<PageResult<SampleOrderEntity>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String region
    ) {
        Specification<SampleOrderEntity> filterSpec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (StringUtils.hasText(keyword)) {
                String like = "%" + keyword.trim() + "%";
                preds.add(cb.or(
                        cb.like(root.get("orderNo"), like),
                        cb.like(root.get("customerName"), like)
                ));
            }
            if (StringUtils.hasText(status)) {
                preds.add(cb.equal(root.get("status"), status));
            }
            if (StringUtils.hasText(region)) {
                preds.add(cb.equal(root.get("region"), region));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };

        Specification<SampleOrderEntity> combined = Specification
                .where(dataScopeSpecs.<SampleOrderEntity>forCurrentUser())
                .and(filterSpec);

        Page<SampleOrderEntity> result = repository.findAll(
                combined,
                PageRequest.of(Math.max(page - 1, 0), Math.min(size, 100), Sort.by(Sort.Direction.DESC, "id"))
        );
        return R.ok(PageResult.from(result));
    }

    /**
     * 查询单个销售订单详情（校验当前用户数据访问权限）。
     *
     * @param id 订单主键 ID
     * @return 订单实体
     */
    @GetMapping("/{id}")
    @SaCheckPermission("sample:order:list")
    @Operation(summary = "查询示例订单详情")
    public R<SampleOrderEntity> get(@PathVariable Long id) {
        SampleOrderEntity entity = repository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "订单不存在"));
        dataScopeSpecs.assertAccessible(entity);
        return R.ok(entity);
    }

    /**
     * 新增销售订单，自动填充归属部门与负责人为当前登录用户。
     *
     * @param req 订单请求体
     * @return 新增后的订单实体
     */
    @PostMapping
    @SaCheckPermission("sample:order:create")
    @AuditLog("新增示例订单")
    @Operation(summary = "新增示例订单")
    public R<SampleOrderEntity> create(@Valid @RequestBody SampleOrderEntity req) {
        if (repository.existsByOrderNo(req.getOrderNo().trim())) {
            throw new BizException(ErrorCode.CONFLICT, "订单编号已存在");
        }
        CurrentUser user = currentUserService.getCurrentUser();
        SampleOrderEntity entity = new SampleOrderEntity();
        entity.setOrderNo(req.getOrderNo().trim());
        entity.setCustomerName(req.getCustomerName().trim());
        entity.setRegion(req.getRegion().trim());
        entity.setAmount(req.getAmount());
        entity.setStatus(StringUtils.hasText(req.getStatus()) ? req.getStatus().trim() : "PENDING");
        entity.setOrderDate(req.getOrderDate());
        entity.setRemark(req.getRemark());
        entity.setDeptId(user.deptId());
        entity.setOwnerId(user.userId());
        return R.ok(repository.save(entity));
    }

    /**
     * 修改指定销售订单（仅允许修改当前用户数据权限范围内的记录）。
     *
     * @param id  订单主键 ID
     * @param req 订单更新请求体
     * @return 更新后的订单实体
     */
    @PutMapping("/{id}")
    @SaCheckPermission("sample:order:update")
    @AuditLog("修改示例订单")
    @Operation(summary = "修改示例订单")
    public R<SampleOrderEntity> update(@PathVariable Long id, @Valid @RequestBody SampleOrderEntity req) {
        SampleOrderEntity entity = repository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "订单不存在"));
        dataScopeSpecs.assertAccessible(entity);

        entity.setCustomerName(req.getCustomerName().trim());
        entity.setRegion(req.getRegion().trim());
        entity.setAmount(req.getAmount());
        entity.setStatus(req.getStatus().trim());
        entity.setOrderDate(req.getOrderDate());
        entity.setRemark(req.getRemark());
        return R.ok(repository.save(entity));
    }

    /**
     * 逻辑删除指定销售订单（校验数据权限后设置 {@code deleted=true}）。
     *
     * @param id 订单主键 ID
     * @return 空成功响应
     */
    @DeleteMapping("/{id}")
    @SaCheckPermission("sample:order:delete")
    @AuditLog("删除示例订单")
    @Operation(summary = "逻辑删除示例订单")
    public R<Void> delete(@PathVariable Long id) {
        SampleOrderEntity entity = repository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "订单不存在"));
        dataScopeSpecs.assertAccessible(entity);
        entity.setDeleted(true);
        repository.save(entity);
        return R.ok();
    }
}
