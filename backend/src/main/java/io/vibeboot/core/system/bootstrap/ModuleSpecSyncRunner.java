package io.vibeboot.core.system.bootstrap;

import io.vibeboot.core.system.entity.SysMenu;
import io.vibeboot.core.system.entity.SysRole;
import io.vibeboot.core.system.repository.SysMenuRepository;
import io.vibeboot.core.system.repository.SysRoleRepository;
import io.vibeboot.core.system.spi.ModuleSpec;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 业务模块菜单与权限自动同步器（优先级 Order=2）：
 * 扫描所有 {@link ModuleSpec} 实现并幂等同步至 {@code sys_menu}，同时完成超级管理员及默认角色授权。
 */
@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
public class ModuleSpecSyncRunner implements ApplicationRunner {

    private final List<ModuleSpec> moduleSpecs;
    private final SysMenuRepository menuRepository;
    private final SysRoleRepository roleRepository;

    /**
     * 遍历所有业务模块声明，注册菜单及按钮权限并同步角色授权。
     *
     * @param args 启动参数
     */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (moduleSpecs.isEmpty()) {
            return;
        }
        SysRole superAdmin = roleRepository.findByCode("SUPER_ADMIN")
                .flatMap(r -> roleRepository.findWithMenusById(r.getId()))
                .orElse(null);

        for (ModuleSpec spec : moduleSpecs) {
            String menuCode = "mod_" + spec.code();
            boolean isNewMenu = menuRepository.findByCode(menuCode).isEmpty();
            SysMenu menu = menuRepository.findByCode(menuCode).orElseGet(SysMenu::new);
            menu.setParentId(0L);
            menu.setCode(menuCode);
            menu.setTitle(spec.title());
            menu.setType("MENU");
            menu.setRoutePath(spec.routePath());
            menu.setComponent(spec.component());
            menu.setIcon(spec.icon());
            menu.setPermCode(spec.listPermission());
            menu.setOrderNo(spec.orderNo());
            menu.setVisible(true);
            menu = menuRepository.save(menu);

            List<SysMenu> registeredMenus = new ArrayList<>();
            registeredMenus.add(menu);

            int btnOrder = 1;
            for (ModuleSpec.PermissionDef perm : spec.permissions()) {
                String btnCode = "btn_" + perm.code().replace(':', '_');
                SysMenu btn = menuRepository.findByCode(btnCode).orElseGet(SysMenu::new);
                btn.setParentId(menu.getId());
                btn.setCode(btnCode);
                btn.setTitle(perm.name());
                btn.setType("BUTTON");
                btn.setPermCode(perm.code());
                btn.setOrderNo(btnOrder++);
                btn.setVisible(false);
                btn = menuRepository.save(btn);
                registeredMenus.add(btn);
            }

            if (superAdmin != null) {
                superAdmin.getMenus().addAll(registeredMenus);
                roleRepository.save(superAdmin);
            }

            if (isNewMenu && spec.defaultRoleCodes() != null) {
                for (String roleCode : spec.defaultRoleCodes()) {
                    roleRepository.findByCode(roleCode)
                            .flatMap(r -> roleRepository.findWithMenusById(r.getId()))
                            .ifPresent(role -> {
                                role.getMenus().addAll(registeredMenus);
                                roleRepository.save(role);
                            });
                }
            }
            log.info("已同步业务模块声明 [{}] -> {}", spec.code(), spec.routePath());
        }
    }
}
