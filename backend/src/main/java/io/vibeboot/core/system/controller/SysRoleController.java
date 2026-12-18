package io.vibeboot.core.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.audit.AuditLog;
import io.vibeboot.core.system.entity.SysMenu;
import io.vibeboot.core.system.entity.SysRole;
import io.vibeboot.core.system.repository.SysMenuRepository;
import io.vibeboot.core.system.repository.SysRoleRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.HashSet;
import java.util.List;

/**
 * 系统角色与权限分配控制器。
 */
@RestController
@RequestMapping(value = "/api/system/roles", name = "系统角色管理模块")
@RequiredArgsConstructor
@Tag(name = "角色管理", description = "角色增删改查与菜单权限分配")
public class SysRoleController {

    private final SysRoleRepository roleRepository;
    private final SysMenuRepository menuRepository;

    /**
     * 查询全部角色列表（含已绑定的菜单权限 ID 集合）。
     *
     * @return 角色列表
     */
    @GetMapping(name = "查询全部角色")
    @SaCheckPermission("system:role:list")
    @Transactional(readOnly = true)
    @Operation(summary = "查询全部角色")
    public R<List<RoleVO>> list() {
        List<RoleVO> list = roleRepository.findAllByOrderByIdAsc().stream()
                .map(this::toVO)
                .toList();
        return R.ok(list);
    }

    /**
     * 新增角色并可同时绑定菜单权限。
     *
     * @param req 角色保存请求
     * @return 新增后的角色视图对象
     */
    @PostMapping(name = "新增角色")
    @SaCheckPermission("system:role:create")
    @AuditLog("新增角色")
    @Transactional
    @Operation(summary = "新增角色")
    public R<RoleVO> create(@Valid @RequestBody RoleSaveReq req) {
        if (roleRepository.findByCode(req.code().trim()).isPresent()) {
            throw new BizException(ErrorCode.CONFLICT, "角色编码已存在");
        }
        SysRole role = new SysRole();
        role.setCode(req.code().trim());
        role.setName(req.name().trim());
        role.setDataScope(StringUtils.hasText(req.dataScope()) ? req.dataScope() : "SELF");
        role.setStatus(StringUtils.hasText(req.status()) ? req.status() : "ACTIVE");
        role.setRemark(req.remark());
        if (req.menuIds() != null) {
            role.setMenus(new HashSet<>(menuRepository.findAllById(req.menuIds())));
        }
        return R.ok(toVO(roleRepository.save(role)));
    }

    /**
     * 更新角色名称、数据权限范围及关联菜单。
     *
     * @param id  角色 ID
     * @param req 角色保存请求
     * @return 更新后的角色视图对象
     */
    @PutMapping(value = "/{id}", name = "更新角色")
    @SaCheckPermission("system:role:update")
    @AuditLog("更新角色")
    @Transactional
    @Operation(summary = "更新角色")
    public R<RoleVO> update(@PathVariable Long id, @Valid @RequestBody RoleSaveReq req) {
        SysRole role = roleRepository.findWithMenusById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "角色不存在"));
        role.setName(req.name().trim());
        role.setDataScope(StringUtils.hasText(req.dataScope()) ? req.dataScope() : role.getDataScope());
        role.setStatus(StringUtils.hasText(req.status()) ? req.status() : role.getStatus());
        role.setRemark(req.remark());
        if (req.menuIds() != null) {
            role.setMenus(new HashSet<>(menuRepository.findAllById(req.menuIds())));
        }
        return R.ok(toVO(roleRepository.save(role)));
    }

    /**
     * 单独为指定角色重新分配菜单与按钮权限。
     *
     * @param id      角色 ID
     * @param menuIds 菜单/按钮 ID 列表
     * @return 更新后的角色视图对象
     */
    @PutMapping(value = "/{id}/menus", name = "分配角色菜单权限")
    @SaCheckPermission("system:role:update")
    @AuditLog("分配角色权限")
    @Transactional
    @Operation(summary = "分配角色菜单权限")
    public R<RoleVO> assignMenus(@PathVariable Long id, @RequestBody List<Long> menuIds) {
        SysRole role = roleRepository.findWithMenusById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "角色不存在"));
        role.setMenus(new HashSet<>(menuRepository.findAllById(menuIds == null ? List.of() : menuIds)));
        return R.ok(toVO(roleRepository.save(role)));
    }

    /**
     * 逻辑删除指定角色（禁止删除超级管理员角色）。
     *
     * @param id 角色 ID
     * @return 空成功响应
     */
    @DeleteMapping(value = "/{id}", name = "删除角色")
    @SaCheckPermission("system:role:delete")
    @AuditLog("删除角色")
    @Transactional
    @Operation(summary = "逻辑删除角色")
    public R<Void> delete(@PathVariable Long id) {
        SysRole role = roleRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "角色不存在"));
        if ("SUPER_ADMIN".equalsIgnoreCase(role.getCode())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "超级管理员角色不可删除");
        }
        role.setDeleted(true);
        roleRepository.save(role);
        return R.ok();
    }

    /**
     * 将角色实体转换为前端视图对象。
     *
     * @param role 角色实体
     * @return 角色视图对象
     */
    private RoleVO toVO(SysRole role) {
        List<Long> menuIds = role.getMenus().stream().map(SysMenu::getId).toList();
        return new RoleVO(role.getId(), role.getCode(), role.getName(),
                role.getDataScope(), role.getStatus(), role.getRemark(), menuIds);
    }

    /** 角色新增/编辑请求参数 */
    public record RoleSaveReq(
            String code,
            @NotBlank(message = "角色名称不能为空") String name,
            String dataScope,
            String status,
            String remark,
            List<Long> menuIds
    ) {
    }

    /** 角色列表/详情视图对象 */
    public record RoleVO(
            Long id,
            String code,
            String name,
            String dataScope,
            String status,
            String remark,
            List<Long> menuIds
    ) {
    }
}
