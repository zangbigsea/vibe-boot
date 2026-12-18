package io.vibeboot.core.system.repository;

import io.vibeboot.core.system.entity.SysMenu;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 系统菜单与按钮权限持久化仓储接口。
 */
public interface SysMenuRepository extends JpaRepository<SysMenu, Long> {

    /**
     * 按菜单唯一编码查询。
     *
     * @param code 菜单编码
     * @return 菜单 Optional
     */
    Optional<SysMenu> findByCode(String code);

    /**
     * 按排序号与主键升序查询全部菜单。
     *
     * @return 菜单列表
     */
    List<SysMenu> findAllByOrderByOrderNoAscIdAsc();
}
