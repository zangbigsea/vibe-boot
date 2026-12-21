package io.vibeboot.core.system.bootstrap;

import io.vibeboot.core.system.entity.SysMenu;
import io.vibeboot.core.system.entity.SysRole;
import io.vibeboot.core.system.entity.SysUser;
import io.vibeboot.core.system.repository.SysMenuRepository;
import io.vibeboot.core.system.repository.SysRoleRepository;
import io.vibeboot.core.system.repository.SysUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 核心底座启动初始化器（优先级 Order=1）：
 * 幂等初始化默认角色菜单绑定及演示用户账号（admin / manager / demo / alice / bob / charlie / analyst）。
 */
@Component
@Order(1)
@RequiredArgsConstructor
public class CoreBootstrapRunner implements ApplicationRunner {

    private final SysUserRepository userRepository;
    private final SysRoleRepository roleRepository;
    private final SysMenuRepository menuRepository;
    private final PasswordEncoder passwordEncoder;

    /**
     * 应用启动后执行角色初始权限绑定与默认用户初始化。
     *
     * @param args 启动参数
     */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        SysRole superAdmin = roleRepository.findByCode("SUPER_ADMIN")
                .flatMap(r -> roleRepository.findWithMenusById(r.getId()))
                .orElseThrow();
        SysRole deptManager = roleRepository.findByCode("DEPT_MANAGER").orElseThrow();
        SysRole salesUser = roleRepository.findByCode("SALES_USER").orElseThrow();
        SysRole biAnalyst = roleRepository.findByCode("BI_ANALYST").orElse(null);
        SysRole deptViewer = roleRepository.findByCode("DEPT_VIEWER").orElse(null);

        // 幂等补齐超级管理员对全量有效菜单与按钮权限的绑定（兼容增量 Flyway 迁移）
        List<SysMenu> allMenus = menuRepository.findAll();
        Set<Long> boundMenuIds = superAdmin.getMenus().stream()
                .map(SysMenu::getId)
                .collect(Collectors.toSet());
        List<SysMenu> missingMenus = allMenus.stream()
                .filter(menu -> !boundMenuIds.contains(menu.getId()))
                .toList();
        if (!missingMenus.isEmpty()) {
            superAdmin.getMenus().addAll(missingMenus);
            roleRepository.save(superAdmin);
        }

        menuRepository.findByCode("home").ifPresent(home -> {
            if (deptManager.getMenus().isEmpty()) {
                deptManager.setMenus(new HashSet<>(Set.of(home)));
                roleRepository.save(deptManager);
            }
            if (salesUser.getMenus().isEmpty()) {
                salesUser.setMenus(new HashSet<>(Set.of(home)));
                roleRepository.save(salesUser);
            }
            if (biAnalyst != null && biAnalyst.getMenus().isEmpty()) {
                biAnalyst.setMenus(new HashSet<>(Set.of(home)));
                roleRepository.save(biAnalyst);
            }
            if (deptViewer != null && deptViewer.getMenus().isEmpty()) {
                deptViewer.setMenus(new HashSet<>(Set.of(home)));
                roleRepository.save(deptViewer);
            }
        });

        ensureUser("admin", "admin123", "系统管理员", 1L, superAdmin);
        ensureUser("manager", "manager123", "销售部经理", 2L, deptManager);
        ensureUser("demo", "demo123", "华东业务员", 3L, salesUser);
        ensureUser("alice", "alice123", "华南业务员", 4L, salesUser);
        ensureUser("bob", "bob123", "华北业务员", 5L, salesUser);
        ensureUser("charlie", "charlie123", "西部业务员", 6L, salesUser);
        if (biAnalyst != null) {
            ensureUser("analyst", "analyst123", "数据分析师", 8L, biAnalyst);
        }
    }

    /**
     * 若指定用户名不存在，则以 BCrypt 加密密码创建初始账号并绑定角色。
     *
     * @param username    用户名
     * @param rawPassword 明文初始密码
     * @param nickname    用户昵称
     * @param deptId      部门 ID
     * @param role        默认角色
     */
    private void ensureUser(String username, String rawPassword, String nickname, Long deptId, SysRole role) {
        if (userRepository.existsByUsername(username)) {
            return;
        }
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setNickname(nickname);
        user.setDeptId(deptId);
        user.setStatus("ACTIVE");
        user.setRoles(new HashSet<>(Set.of(role)));
        userRepository.save(user);
    }
}
