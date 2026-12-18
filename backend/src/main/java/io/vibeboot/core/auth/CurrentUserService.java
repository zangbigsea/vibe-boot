package io.vibeboot.core.auth;

import cn.dev33.satoken.stp.StpUtil;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.system.entity.SysDept;
import io.vibeboot.core.system.entity.SysMenu;
import io.vibeboot.core.system.entity.SysRole;
import io.vibeboot.core.system.entity.SysUser;
import io.vibeboot.core.system.repository.SysDeptRepository;
import io.vibeboot.core.system.repository.SysRoleRepository;
import io.vibeboot.core.system.repository.SysUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 当前用户上下文解析服务，负责从数据库聚合用户的角色、菜单权限及可访问部门范围。
 */
@Service
@RequiredArgsConstructor
public class CurrentUserService {

    private final SysUserRepository userRepository;
    private final SysRoleRepository roleRepository;
    private final SysDeptRepository deptRepository;

    /**
     * 获取当前请求已登录用户的上下文信息。
     *
     * @return 当前用户快照
     */
    @Transactional(readOnly = true)
    public CurrentUser getCurrentUser() {
        long userId = StpUtil.getLoginIdAsLong();
        return loadByUserId(userId);
    }

    /**
     * 根据用户 ID 加载完整权限与数据范围上下文。
     *
     * @param userId 用户 ID
     * @return 用户上下文快照
     */
    @Transactional(readOnly = true)
    public CurrentUser loadByUserId(Long userId) {
        SysUser user = userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new BizException(ErrorCode.UNAUTHORIZED, "用户不存在"));
        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号已被停用");
        }

        List<SysRole> activeRoles = user.getRoles().stream()
                .filter(r -> "ACTIVE".equalsIgnoreCase(r.getStatus()))
                .toList();

        Set<String> roleCodes = activeRoles.stream()
                .map(SysRole::getCode)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        DataScopeType broadestScope = DataScopeType.SELF;
        for (SysRole role : activeRoles) {
            broadestScope = DataScopeType.broadest(broadestScope, DataScopeType.fromCode(role.getDataScope()));
        }
        if (roleCodes.contains("SUPER_ADMIN")) {
            broadestScope = DataScopeType.ALL;
        }

        Set<String> permissions = new LinkedHashSet<>();
        if (roleCodes.contains("SUPER_ADMIN")) {
            permissions.add("*");
        } else if (!activeRoles.isEmpty()) {
            List<Long> roleIds = activeRoles.stream().map(SysRole::getId).toList();
            for (SysRole role : roleRepository.findWithMenusByIdIn(roleIds)) {
                for (SysMenu menu : role.getMenus()) {
                    if (menu.getPermCode() != null && !menu.getPermCode().isBlank()) {
                        permissions.add(menu.getPermCode());
                    }
                }
            }
        }

        Set<Long> accessibleDeptIds = resolveAccessibleDeptIds(user.getDeptId(), broadestScope);

        return new CurrentUser(
                user.getId(),
                user.getUsername(),
                user.getNickname(),
                user.getDeptId(),
                roleCodes,
                permissions,
                broadestScope,
                accessibleDeptIds
        );
    }

    /**
     * 根据用户所属部门及数据范围，解析有权限访问的部门 ID 集合。
     *
     * @param deptId 用户所属部门 ID
     * @param scope  最大数据权限范围
     * @return 可访问部门 ID 集合
     */
    private Set<Long> resolveAccessibleDeptIds(Long deptId, DataScopeType scope) {
        if (scope == DataScopeType.ALL || scope == DataScopeType.SELF || deptId == null) {
            return Set.of();
        }
        if (scope == DataScopeType.DEPT) {
            return Set.of(deptId);
        }
        Set<Long> ids = new LinkedHashSet<>();
        ids.add(deptId);
        deptRepository.findById(deptId).ifPresent(currentDept -> {
            String childPrefix = currentDept.getAncestors() + "," + currentDept.getId();
            for (SysDept dept : deptRepository.findAllByOrderByOrderNoAscIdAsc()) {
                if (dept.getAncestors().equals(childPrefix) || dept.getAncestors().startsWith(childPrefix + ",")) {
                    ids.add(dept.getId());
                }
            }
        });
        return ids;
    }
}
