package io.vibeboot.core.bi;

import io.vibeboot.core.bi.model.DashboardSpec;
import io.vibeboot.core.system.entity.SysMenu;
import io.vibeboot.core.system.repository.SysMenuRepository;
import io.vibeboot.core.system.repository.SysRoleRepository;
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
 * BI 看板菜单自动同步器（优先级 Order=3）：
 * 自动创建“数据分析”目录菜单，并将所有已注册的声明式看板及 BI 配置预览页注册到菜单树与演示角色中。
 */
@Slf4j
@Component
@Order(3)
@RequiredArgsConstructor
public class BiMenuSyncRunner implements ApplicationRunner {

    private final BiRegistry biRegistry;
    private final SysMenuRepository menuRepository;
    private final SysRoleRepository roleRepository;

    /**
     * 启动时幂等同步 BI 目录、各声明式看板菜单与 BI 配置预览页菜单。
     *
     * @param args 启动参数
     */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean isNewBiDir = menuRepository.findByCode("bi").isEmpty();
        SysMenu biDir = menuRepository.findByCode("bi").orElseGet(SysMenu::new);
        biDir.setParentId(0L);
        biDir.setCode("bi");
        biDir.setTitle("数据分析");
        biDir.setType("DIR");
        biDir.setRoutePath("/bi");
        biDir.setIcon("DataAnalysis");
        biDir.setOrderNo(30);
        biDir.setVisible(true);
        biDir = menuRepository.save(biDir);

        List<SysMenu> allBiMenus = new ArrayList<>();
        allBiMenus.add(biDir);

        List<SysMenu> newlyCreatedMenus = new ArrayList<>();
        if (isNewBiDir) {
            newlyCreatedMenus.add(biDir);
        }

        for (DashboardSpec spec : biRegistry.listDashboards()) {
            String menuCode = "bi_dash_" + spec.getCode();
            boolean isNew = menuRepository.findByCode(menuCode).isEmpty();
            SysMenu menu = menuRepository.findByCode(menuCode).orElseGet(SysMenu::new);
            menu.setParentId(biDir.getId());
            menu.setCode(menuCode);
            menu.setTitle(spec.getTitle());
            menu.setType("MENU");
            menu.setRoutePath("/bi/view/" + spec.getCode());
            menu.setComponent("core/bi/BiDashboardPage");
            menu.setIcon(spec.getMenu() != null && spec.getMenu().getIcon() != null
                    ? spec.getMenu().getIcon() : "DataAnalysis");
            menu.setPermCode(spec.getPermission());
            menu.setOrderNo(spec.getMenu() != null && spec.getMenu().getOrder() != null
                    ? spec.getMenu().getOrder() : 10);
            menu.setVisible(true);
            menu = menuRepository.save(menu);
            allBiMenus.add(menu);
            if (isNew) {
                newlyCreatedMenus.add(menu);
            }
            log.info("已同步声明式 BI 看板菜单 [{}] -> {}", spec.getCode(), menu.getRoutePath());
        }

        String studioCode = "bi_studio";
        boolean isNewStudio = menuRepository.findByCode(studioCode).isEmpty();
        SysMenu studio = menuRepository.findByCode(studioCode).orElseGet(SysMenu::new);
        studio.setParentId(biDir.getId());
        studio.setCode(studioCode);
        studio.setTitle("BI 配置校验台");
        studio.setType("MENU");
        studio.setRoutePath("/bi/studio");
        studio.setComponent("core/bi/BiStudioView");
        studio.setIcon("MagicStick");
        studio.setPermCode("bi:studio:view");
        studio.setOrderNo(99);
        studio.setVisible(true);
        studio = menuRepository.save(studio);
        allBiMenus.add(studio);
        if (isNewStudio) {
            newlyCreatedMenus.add(studio);
        }

        roleRepository.findByCode("SUPER_ADMIN")
                .flatMap(r -> roleRepository.findWithMenusById(r.getId()))
                .ifPresent(role -> {
                    role.getMenus().addAll(allBiMenus);
                    roleRepository.save(role);
                });

        if (!newlyCreatedMenus.isEmpty()) {
            for (String roleCode : List.of("DEPT_MANAGER", "SALES_USER")) {
                roleRepository.findByCode(roleCode)
                        .flatMap(r -> roleRepository.findWithMenusById(r.getId()))
                        .ifPresent(role -> {
                            role.getMenus().addAll(newlyCreatedMenus);
                            roleRepository.save(role);
                        });
            }
        }
    }
}
