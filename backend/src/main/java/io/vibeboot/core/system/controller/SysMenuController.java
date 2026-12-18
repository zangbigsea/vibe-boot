package io.vibeboot.core.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.entity.SysMenu;
import io.vibeboot.core.system.repository.SysMenuRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

/**
 * 系统菜单与权限树查询控制器，供角色管理界面勾选授权使用。
 */
@RestController
@RequestMapping(value = "/api/system/menus", name = "系统菜单权限模块")
@RequiredArgsConstructor
@Tag(name = "菜单权限", description = "菜单与按钮权限树查询")
public class SysMenuController {

    private final SysMenuRepository menuRepository;

    /**
     * 获取完整菜单及按钮权限树。
     *
     * @return 菜单权限树列表
     */
    @GetMapping(value = "/tree", name = "获取菜单权限树")
    @SaCheckPermission("system:role:list")
    @Operation(summary = "获取完整菜单与权限树")
    public R<List<MenuTreeNodeVO>> tree() {
        List<SysMenu> all = menuRepository.findAllByOrderByOrderNoAscIdAsc();
        Map<Long, List<SysMenu>> byParent = new HashMap<>();
        for (SysMenu m : all) {
            byParent.computeIfAbsent(m.getParentId(), k -> new ArrayList<>()).add(m);
        }
        return R.ok(buildTree(0L, byParent));
    }

    /**
     * 递归组装菜单权限树节点。
     *
     * @param parentId 父级菜单 ID
     * @param byParent 按父级 ID 分组的映射表
     * @return 子节点列表
     */
    private List<MenuTreeNodeVO> buildTree(Long parentId, Map<Long, List<SysMenu>> byParent) {
        return byParent.getOrDefault(parentId, List.of()).stream()
                .map(m -> new MenuTreeNodeVO(m.getId(), m.getCode(), m.getTitle(), m.getType(),
                        m.getPermCode(), buildTree(m.getId(), byParent)))
                .toList();
    }

    /** 菜单权限树节点视图对象 */
    public record MenuTreeNodeVO(
            Long id,
            String code,
            String title,
            String type,
            String permCode,
            List<MenuTreeNodeVO> children
    ) {
    }
}
