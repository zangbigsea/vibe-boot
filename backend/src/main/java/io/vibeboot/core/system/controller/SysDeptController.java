package io.vibeboot.core.system.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.audit.AuditLog;
import io.vibeboot.core.system.entity.SysDept;
import io.vibeboot.core.system.repository.SysDeptRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import cn.dev33.satoken.annotation.SaCheckPermission;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 系统组织部门管理控制器，提供部门平铺列表、树形结构与新增功能。
 */
@RestController
@RequestMapping(value = "/api/system/depts", name = "系统部门管理模块")
@RequiredArgsConstructor
@Tag(name = "部门管理", description = "组织部门查询与维护")
public class SysDeptController {

    private final SysDeptRepository deptRepository;

    /**
     * 查询全部部门平铺列表（任意登录用户可用于下拉选择）。
     *
     * @return 部门视图列表
     */
    @GetMapping(name = "查询部门平铺列表")
    @Operation(summary = "查询部门平铺列表")
    public R<List<DeptVO>> list() {
        return R.ok(deptRepository.findAllByOrderByOrderNoAscIdAsc().stream()
                .map(this::toVO)
                .toList());
    }

    /**
     * 查询嵌套的部门树形结构。
     *
     * @return 部门树列表
     */
    @GetMapping(value = "/tree", name = "获取部门树形结构")
    @Operation(summary = "获取部门树形结构")
    public R<List<DeptNodeVO>> tree() {
        List<SysDept> all = deptRepository.findAllByOrderByOrderNoAscIdAsc();
        Map<Long, List<SysDept>> byParent = new HashMap<>();
        for (SysDept d : all) {
            byParent.computeIfAbsent(d.getParentId(), k -> new ArrayList<>()).add(d);
        }
        return R.ok(buildTree(0L, byParent));
    }

    /**
     * 新增部门并自动计算祖级 {@code ancestors} 路径。
     *
     * @param req 部门保存请求
     * @return 新增后的部门视图对象
     */
    @PostMapping(name = "新增部门")
    @SaCheckPermission("system:user:create")
    @AuditLog("新增部门")
    @Operation(summary = "新增部门")
    public R<DeptVO> create(@Valid @RequestBody DeptSaveReq req) {
        long parentId = req.parentId() != null ? req.parentId() : 0L;
        String ancestors = "0";
        if (parentId > 0) {
            SysDept parent = deptRepository.findById(parentId)
                    .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "上级部门不存在"));
            ancestors = parent.getAncestors() + "," + parent.getId();
        }
        SysDept dept = new SysDept();
        dept.setParentId(parentId);
        dept.setName(req.name().trim());
        dept.setAncestors(ancestors);
        dept.setOrderNo(req.orderNo() != null ? req.orderNo() : 0);
        dept.setStatus("ACTIVE");
        return R.ok(toVO(deptRepository.save(dept)));
    }

    /**
     * 将部门实体转换为对外视图对象。
     *
     * @param d 部门实体
     * @return 部门视图对象
     */
    private DeptVO toVO(SysDept d) {
        return new DeptVO(d.getId(), d.getParentId(), d.getName(), d.getAncestors(), d.getOrderNo(), d.getStatus());
    }

    /**
     * 递归组装部门树形节点。
     *
     * @param parentId 父部门 ID
     * @param byParent 按父部门分组的映射表
     * @return 子部门节点列表
     */
    private List<DeptNodeVO> buildTree(Long parentId, Map<Long, List<SysDept>> byParent) {
        return byParent.getOrDefault(parentId, List.of()).stream()
                .map(d -> new DeptNodeVO(d.getId(), d.getParentId(), d.getName(), d.getOrderNo(),
                        buildTree(d.getId(), byParent)))
                .toList();
    }

    /** 新增部门请求参数 */
    public record DeptSaveReq(
            Long parentId,
            @NotBlank(message = "部门名称不能为空") String name,
            Integer orderNo
    ) {
    }

    /** 部门视图对象 */
    public record DeptVO(Long id, Long parentId, String name, String ancestors, Integer orderNo, String status) {
    }

    /** 部门树节点视图对象 */
    public record DeptNodeVO(Long id, Long parentId, String name, Integer orderNo, List<DeptNodeVO> children) {
    }
}
