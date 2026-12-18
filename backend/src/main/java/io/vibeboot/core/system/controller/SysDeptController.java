package io.vibeboot.core.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.audit.AuditLog;
import io.vibeboot.core.system.entity.SysDept;
import io.vibeboot.core.system.repository.SysDeptRepository;
import io.vibeboot.core.system.repository.SysUserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 系统组织部门管理控制器，提供部门平铺列表、树形结构查询与完整增删改接口。
 */
@RestController
@RequestMapping(value = "/api/system/depts", name = "系统部门管理模块")
@RequiredArgsConstructor
@Tag(name = "部门管理", description = "组织部门树形查询与增删改维护")
public class SysDeptController {

    /** 顶级部门父节点 ID */
    private static final long ROOT_PARENT_ID = 0L;

    /** 顶级部门祖级路径 */
    private static final String ROOT_ANCESTORS = "0";

    /** 部门启用状态编码 */
    private static final String STATUS_ACTIVE = "ACTIVE";

    /** 部门停用状态编码 */
    private static final String STATUS_DISABLED = "DISABLED";

    private final SysDeptRepository deptRepository;
    private final SysUserRepository userRepository;

    /**
     * 查询部门平铺列表（任意登录用户可用于下拉选择，支持按关键字和状态筛选）。
     *
     * @param keyword 部门名称关键字（可选）
     * @param status  部门状态编码（可选）
     * @return 部门视图列表
     */
    @GetMapping(name = "查询部门平铺列表")
    @Transactional(readOnly = true)
    @Operation(summary = "查询部门平铺列表")
    public R<List<DeptVO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status
    ) {
        return R.ok(deptRepository.findAllByOrderByOrderNoAscIdAsc().stream()
                .filter(d -> matchesDept(d, keyword, status))
                .map(this::toVO)
                .toList());
    }

    /**
     * 查询嵌套的部门树形结构（命中筛选条件时保留完整祖先路径）。
     *
     * @param keyword 部门名称关键字（可选）
     * @param status  部门状态编码（可选）
     * @return 部门树列表
     */
    @GetMapping(value = "/tree", name = "获取部门树形结构")
    @Transactional(readOnly = true)
    @Operation(summary = "获取部门树形结构")
    public R<List<DeptNodeVO>> tree(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status
    ) {
        List<SysDept> all = deptRepository.findAllByOrderByOrderNoAscIdAsc();
        Map<Long, List<SysDept>> byParent = new HashMap<>(16);
        for (SysDept d : all) {
            byParent.computeIfAbsent(d.getParentId(), k -> new ArrayList<>()).add(d);
        }
        return R.ok(buildFilteredTree(ROOT_PARENT_ID, byParent, keyword, status));
    }

    /**
     * 新增部门并自动计算祖级 {@code ancestors} 路径。
     *
     * @param req 部门保存请求
     * @return 新增后的部门视图对象
     */
    @PostMapping(name = "新增部门")
    @SaCheckPermission("system:dept:create")
    @AuditLog("新增部门")
    @Transactional(rollbackFor = Exception.class)
    @Operation(summary = "新增部门")
    public R<DeptVO> create(@Valid @RequestBody DeptSaveReq req) {
        long parentId = req.parentId() != null ? req.parentId() : ROOT_PARENT_ID;
        String trimmedName = req.name().trim();
        String status = normalizeStatus(req.status());

        String ancestors = ROOT_ANCESTORS;
        if (parentId > ROOT_PARENT_ID) {
            SysDept parent = deptRepository.findById(parentId)
                    .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "上级部门不存在"));
            if (!STATUS_ACTIVE.equals(parent.getStatus())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "停用部门下不可新增子部门");
            }
            ancestors = parent.getAncestors() + "," + parent.getId();
        }
        if (deptRepository.existsByParentIdAndName(parentId, trimmedName)) {
            throw new BizException(ErrorCode.CONFLICT, "同级部门名称已存在");
        }

        SysDept dept = new SysDept();
        dept.setParentId(parentId);
        dept.setName(trimmedName);
        dept.setAncestors(ancestors);
        dept.setOrderNo(req.orderNo() != null ? req.orderNo() : 0);
        dept.setStatus(status);
        return R.ok(toVO(deptRepository.save(dept)));
    }

    /**
     * 更新部门基础信息及上级层级，当发生层级迁移时同步级联刷新子孙部门的 {@code ancestors} 路径。
     *
     * @param id  部门 ID
     * @param req 部门保存请求
     * @return 更新后的部门视图对象
     */
    @PutMapping(value = "/{id}", name = "更新部门")
    @SaCheckPermission("system:dept:update")
    @AuditLog("更新部门")
    @Transactional(rollbackFor = Exception.class)
    @Operation(summary = "更新部门")
    public R<DeptVO> update(@PathVariable Long id, @Valid @RequestBody DeptSaveReq req) {
        SysDept dept = deptRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "部门不存在"));
        long newParentId = req.parentId() != null ? req.parentId() : ROOT_PARENT_ID;
        if (Objects.equals(id, newParentId)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "上级部门不能选择自身");
        }

        String oldAncestors = dept.getAncestors();
        String oldPrefix = oldAncestors + "," + dept.getId();
        String newAncestors = ROOT_ANCESTORS;
        if (newParentId > ROOT_PARENT_ID) {
            SysDept newParent = deptRepository.findById(newParentId)
                    .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "上级部门不存在"));
            if (isDescendantAncestors(newParent.getAncestors(), oldPrefix)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "上级部门不能选择当前部门的子孙部门");
            }
            newAncestors = newParent.getAncestors() + "," + newParent.getId();
        }

        String trimmedName = req.name().trim();
        if (deptRepository.existsByParentIdAndNameAndIdNot(newParentId, trimmedName, id)) {
            throw new BizException(ErrorCode.CONFLICT, "同级部门名称已存在");
        }
        String status = req.status() != null ? normalizeStatus(req.status()) : dept.getStatus();

        dept.setParentId(newParentId);
        dept.setName(trimmedName);
        dept.setAncestors(newAncestors);
        dept.setOrderNo(req.orderNo() != null ? req.orderNo() : dept.getOrderNo());
        dept.setStatus(status);
        SysDept saved = deptRepository.save(dept);

        if (!Objects.equals(oldAncestors, newAncestors)) {
            cascadeUpdateChildrenAncestors(oldPrefix, newAncestors + "," + saved.getId());
        }
        return R.ok(toVO(saved));
    }

    /**
     * 逻辑删除指定部门（存在子部门或关联用户时拒绝删除）。
     *
     * @param id 部门 ID
     * @return 空成功响应
     */
    @DeleteMapping(value = "/{id}", name = "删除部门")
    @SaCheckPermission("system:dept:delete")
    @AuditLog("删除部门")
    @Transactional(rollbackFor = Exception.class)
    @Operation(summary = "逻辑删除部门")
    public R<Void> delete(@PathVariable Long id) {
        SysDept dept = deptRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "部门不存在"));
        if (deptRepository.existsByParentId(id)) {
            throw new BizException(ErrorCode.CONFLICT, "存在下级部门，请先删除或迁移子部门");
        }
        if (userRepository.existsByDeptId(id)) {
            throw new BizException(ErrorCode.CONFLICT, "该部门下存在用户，无法删除");
        }
        dept.setDeleted(true);
        deptRepository.save(dept);
        return R.ok();
    }

    /**
     * 级联更新子孙部门的祖级路径前缀，确保行级部门数据权限范围保持准确。
     *
     * @param oldPrefix 原祖级路径前缀
     * @param newPrefix 新祖级路径前缀
     */
    private void cascadeUpdateChildrenAncestors(String oldPrefix, String newPrefix) {
        List<SysDept> candidates = deptRepository.findByAncestorsStartingWith(oldPrefix);
        List<SysDept> toUpdate = new ArrayList<>();
        for (SysDept child : candidates) {
            if (isDescendantAncestors(child.getAncestors(), oldPrefix)) {
                child.setAncestors(newPrefix + child.getAncestors().substring(oldPrefix.length()));
                toUpdate.add(child);
            }
        }
        if (!toUpdate.isEmpty()) {
            deptRepository.saveAll(toUpdate);
        }
    }

    /**
     * 精确判断目标祖级路径是否归属于指定前缀节点之下（避免 0,1 误匹配 0,10）。
     *
     * @param ancestors 目标节点的祖级路径
     * @param prefix    祖先节点路径前缀
     * @return 是否为子孙节点路径
     */
    private boolean isDescendantAncestors(String ancestors, String prefix) {
        return ancestors.equals(prefix) || ancestors.startsWith(prefix + ",");
    }

    /**
     * 校验并规范化部门状态编码。
     *
     * @param rawStatus 原始状态字符串
     * @return 规范化后的状态编码
     */
    private String normalizeStatus(String rawStatus) {
        if (!StringUtils.hasText(rawStatus)) {
            return STATUS_ACTIVE;
        }
        String normalized = rawStatus.trim().toUpperCase(Locale.ROOT);
        if (!STATUS_ACTIVE.equals(normalized) && !STATUS_DISABLED.equals(normalized)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "部门状态仅支持 ACTIVE 或 DISABLED");
        }
        return normalized;
    }

    /**
     * 判断单个部门是否满足关键字及状态筛选条件。
     *
     * @param dept    部门实体
     * @param keyword 名称关键字
     * @param status  状态编码
     * @return 是否命中筛选条件
     */
    private boolean matchesDept(SysDept dept, String keyword, String status) {
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim().toLowerCase(Locale.ROOT);
            if (dept.getName() == null || !dept.getName().toLowerCase(Locale.ROOT).contains(kw)) {
                return false;
            }
        }
        if (StringUtils.hasText(status)) {
            return status.trim().equalsIgnoreCase(dept.getStatus());
        }
        return true;
    }

    /**
     * 递归组装部门树形节点，并在存在筛选条件时保留命中节点的祖先链。
     *
     * @param parentId 父部门 ID
     * @param byParent 按父部门分组的映射表
     * @param keyword  名称关键字
     * @param status   状态编码
     * @return 过滤后的部门树节点列表
     */
    private List<DeptNodeVO> buildFilteredTree(
            Long parentId,
            Map<Long, List<SysDept>> byParent,
            String keyword,
            String status
    ) {
        boolean hasFilter = StringUtils.hasText(keyword) || StringUtils.hasText(status);
        List<DeptNodeVO> result = new ArrayList<>();
        for (SysDept d : byParent.getOrDefault(parentId, List.of())) {
            List<DeptNodeVO> children = buildFilteredTree(d.getId(), byParent, keyword, status);
            if (!hasFilter || matchesDept(d, keyword, status) || !children.isEmpty()) {
                result.add(new DeptNodeVO(
                        d.getId(),
                        d.getParentId(),
                        d.getName(),
                        d.getAncestors(),
                        d.getOrderNo(),
                        d.getStatus(),
                        d.getCreatedAt(),
                        children
                ));
            }
        }
        return result;
    }

    /**
     * 将部门实体转换为对外视图对象。
     *
     * @param d 部门实体
     * @return 部门视图对象
     */
    private DeptVO toVO(SysDept d) {
        return new DeptVO(
                d.getId(),
                d.getParentId(),
                d.getName(),
                d.getAncestors(),
                d.getOrderNo(),
                d.getStatus(),
                d.getCreatedAt()
        );
    }

    /** 新增或更新部门请求参数 */
    public record DeptSaveReq(
            Long parentId,
            @NotBlank(message = "部门名称不能为空")
            @Size(max = 100, message = "部门名称长度不能超过100")
            String name,
            @Min(value = 0, message = "排序号不能为负数")
            Integer orderNo,
            String status
    ) {
    }

    /** 部门平铺视图对象 */
    public record DeptVO(
            Long id,
            Long parentId,
            String name,
            String ancestors,
            Integer orderNo,
            String status,
            LocalDateTime createdAt
    ) {
    }

    /** 部门树节点视图对象 */
    public record DeptNodeVO(
            Long id,
            Long parentId,
            String name,
            String ancestors,
            Integer orderNo,
            String status,
            LocalDateTime createdAt,
            List<DeptNodeVO> children
    ) {
    }
}
