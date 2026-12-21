package io.vibeboot.core.bi;

import io.vibeboot.core.auth.CurrentUser;
import io.vibeboot.core.bi.entity.BiPublishVersionEntity;
import io.vibeboot.core.bi.repository.BiPublishVersionRepository;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.system.entity.SysMenu;
import io.vibeboot.core.system.entity.SysRole;
import io.vibeboot.core.system.repository.SysMenuRepository;
import io.vibeboot.core.system.repository.SysRoleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 低代码 BI 发布支撑服务（供报表与看板共用）：
 * 统一管理发布版本快照（{@code bi_publish_version}）、历史版本追溯回滚、
 * 「数据分析」目录动态菜单挂载卸载与角色批量授权。
 */
@Service
@RequiredArgsConstructor
public class BiPublishSupportService {

    private final BiPublishVersionRepository versionRepository;
    private final SysMenuRepository menuRepository;
    private final SysRoleRepository roleRepository;

    /**
     * 记录一次发布或回滚版本快照。
     *
     * @param resourceType 资源类型（REPORT / DASHBOARD）
     * @param resourceId   资源主键 ID
     * @param resourceCode 资源编码
     * @param versionNo    递增版本号
     * @param title        资源标题
     * @param configJson   配置 JSON 快照
     * @param remark       版本说明
     * @param operator     操作人上下文
     */
    @Transactional(rollbackFor = Exception.class)
    public void recordVersion(
            String resourceType,
            Long resourceId,
            String resourceCode,
            int versionNo,
            String title,
            String configJson,
            String remark,
            CurrentUser operator
    ) {
        BiPublishVersionEntity entity = new BiPublishVersionEntity();
        entity.setResourceType(resourceType);
        entity.setResourceId(resourceId);
        entity.setResourceCode(resourceCode);
        entity.setVersionNo(versionNo);
        entity.setTitle(title);
        entity.setConfigJson(configJson);
        entity.setRemark(remark);
        if (operator != null) {
            entity.setPublishedBy(operator.userId());
            entity.setPublishedByName(operator.nickname() != null ? operator.nickname() : operator.username());
        }
        entity.setPublishedAt(LocalDateTime.now());
        versionRepository.save(entity);
    }

    /**
     * 查询指定资源的历史发布版本快照列表（按版本号倒序）。
     *
     * @param resourceType 资源类型（REPORT / DASHBOARD）
     * @param resourceId   资源主键 ID
     * @return 版本快照列表
     */
    @Transactional(readOnly = true)
    public List<PublishVersionVO> listVersions(String resourceType, Long resourceId) {
        return versionRepository.findByResourceTypeAndResourceIdOrderByVersionNoDesc(resourceType, resourceId).stream()
                .map(v -> new PublishVersionVO(
                        v.getId(),
                        v.getVersionNo(),
                        v.getTitle(),
                        v.getRemark(),
                        v.getPublishedByName(),
                        v.getPublishedAt(),
                        v.getConfigJson()
                ))
                .toList();
    }

    /**
     * 查找指定资源的目标版本号快照，不存在时抛出 404 业务异常。
     *
     * @param resourceType 资源类型（REPORT / DASHBOARD）
     * @param resourceId   资源主键 ID
     * @param versionNo    目标版本号
     * @return 版本快照视图
     */
    @Transactional(readOnly = true)
    public PublishVersionVO findVersion(String resourceType, Long resourceId, int versionNo) {
        return versionRepository.findByResourceTypeAndResourceIdOrderByVersionNoDesc(resourceType, resourceId).stream()
                .filter(v -> Objects.equals(v.getVersionNo(), versionNo))
                .findFirst()
                .map(v -> new PublishVersionVO(
                        v.getId(),
                        v.getVersionNo(),
                        v.getTitle(),
                        v.getRemark(),
                        v.getPublishedByName(),
                        v.getPublishedAt(),
                        v.getConfigJson()
                ))
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "未找到指定发布版本 v" + versionNo));
    }

    /**
     * 同步已发布资源在「数据分析」目录下的菜单挂载与角色权限绑定。
     *
     * @param menuCode          菜单唯一编码（如 bi_rpt_sales_detail）
     * @param title             菜单标题
     * @param routePath         前端路由路径
     * @param component         前端视图组件路径
     * @param icon              图标名称
     * @param permCode          权限码
     * @param orderNo           排序号
     * @param mountMenu         是否挂载到「数据分析」菜单目录
     * @param authorizedRoleIds 授权角色 ID 列表（为 null 时保留现有非超管角色授权不变）
     */
    @Transactional(rollbackFor = Exception.class)
    public void syncPublishedMenu(
            String menuCode,
            String title,
            String routePath,
            String component,
            String icon,
            String permCode,
            int orderNo,
            boolean mountMenu,
            List<Long> authorizedRoleIds
    ) {
        if (!mountMenu) {
            unmountMenu(menuCode);
            return;
        }

        SysMenu biDir = menuRepository.findByCode("bi")
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "缺少「数据分析」目录菜单(bi)"));

        SysMenu menu = menuRepository.findByCode(menuCode).orElseGet(SysMenu::new);
        menu.setParentId(biDir.getId());
        menu.setCode(menuCode);
        menu.setTitle(title);
        menu.setType("MENU");
        menu.setRoutePath(routePath);
        menu.setComponent(component);
        menu.setIcon(icon != null && !icon.isBlank() ? icon : "Document");
        menu.setPermCode(permCode);
        menu.setOrderNo(orderNo);
        menu.setVisible(true);
        SysMenu savedMenu = menuRepository.save(menu);

        List<Long> allRoleIds = roleRepository.findAllByOrderByIdAsc().stream()
                .map(SysRole::getId)
                .toList();
        if (allRoleIds.isEmpty()) {
            return;
        }
        List<SysRole> roles = roleRepository.findWithMenusByIdIn(allRoleIds);
        Set<Long> targetRoleIds = authorizedRoleIds != null ? new HashSet<>(authorizedRoleIds) : null;

        for (SysRole role : roles) {
            if ("SUPER_ADMIN".equals(role.getCode())) {
                boolean added = addMenuIfAbsent(role, biDir);
                if (addMenuIfAbsent(role, savedMenu) || added) {
                    roleRepository.save(role);
                }
                continue;
            }
            if (targetRoleIds == null) {
                continue;
            }
            if (targetRoleIds.contains(role.getId())) {
                boolean dirAdded = addMenuIfAbsent(role, biDir);
                boolean menuAdded = addMenuIfAbsent(role, savedMenu);
                if (dirAdded || menuAdded) {
                    roleRepository.save(role);
                }
            } else {
                boolean removed = role.getMenus().removeIf(m -> Objects.equals(m.getId(), savedMenu.getId()));
                if (removed) {
                    roleRepository.save(role);
                }
            }
        }
    }

    /**
     * 卸载已挂载的「数据分析」子菜单（同时清理角色菜单关联）。
     *
     * @param menuCode 菜单编码
     */
    @Transactional(rollbackFor = Exception.class)
    public void unmountMenu(String menuCode) {
        menuRepository.findByCode(menuCode).ifPresent(menu -> {
            menuRepository.deleteRoleMenuBindings(menu.getId());
            menuRepository.delete(menu);
        });
    }

    /**
     * 查询当前已绑定指定菜单的角色 ID 列表（用于发布授权弹窗回显）。
     *
     * @param menuCode 菜单编码
     * @return 已授权角色 ID 列表
     */
    @Transactional(readOnly = true)
    public List<Long> getAuthorizedRoleIds(String menuCode) {
        Optional<SysMenu> menuOpt = menuRepository.findByCode(menuCode);
        if (menuOpt.isEmpty()) {
            return List.of();
        }
        Long menuId = menuOpt.get().getId();
        List<Long> allRoleIds = roleRepository.findAllByOrderByIdAsc().stream()
                .map(SysRole::getId)
                .toList();
        if (allRoleIds.isEmpty()) {
            return List.of();
        }
        return roleRepository.findWithMenusByIdIn(allRoleIds).stream()
                .filter(role -> role.getMenus().stream().anyMatch(m -> Objects.equals(m.getId(), menuId)))
                .map(SysRole::getId)
                .toList();
    }

    /**
     * 查询可分配权限的启用角色列表。
     *
     * @return 角色轻量选项列表
     */
    @Transactional(readOnly = true)
    public List<RoleOptionVO> listAssignableRoles() {
        return roleRepository.findAllByOrderByIdAsc().stream()
                .filter(r -> "ACTIVE".equalsIgnoreCase(r.getStatus()))
                .map(r -> new RoleOptionVO(r.getId(), r.getCode(), r.getName(), r.getDataScope()))
                .toList();
    }

    private boolean addMenuIfAbsent(SysRole role, SysMenu target) {
        boolean exists = role.getMenus().stream().anyMatch(m -> Objects.equals(m.getId(), target.getId()));
        if (!exists) {
            role.getMenus().add(target);
            return true;
        }
        return false;
    }

    /** 发布版本快照视图对象 */
    public record PublishVersionVO(
            Long id,
            Integer versionNo,
            String title,
            String remark,
            String publishedByName,
            LocalDateTime publishedAt,
            String configJson
    ) {
    }

    /** 可授权角色下拉选项视图对象 */
    public record RoleOptionVO(Long id, String code, String name, String dataScope) {
    }
}
