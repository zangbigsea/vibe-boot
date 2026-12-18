package io.vibeboot.core.system.repository;

import io.vibeboot.core.system.entity.SysRole;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 系统角色持久化仓储接口。
 */
public interface SysRoleRepository extends JpaRepository<SysRole, Long> {

    /**
     * 按角色唯一编码查询角色。
     *
     * @param code 角色编码
     * @return 角色 Optional
     */
    Optional<SysRole> findByCode(String code);

    /**
     * 根据角色 ID 抓取角色及其关联菜单权限集合。
     *
     * @param id 角色 ID
     * @return 角色 Optional
     */
    @EntityGraph(attributePaths = "menus")
    Optional<SysRole> findWithMenusById(Long id);

    /**
     * 批量查询多个角色并立即加载其菜单权限集合。
     *
     * @param ids 角色 ID 集合
     * @return 角色列表
     */
    @EntityGraph(attributePaths = "menus")
    List<SysRole> findWithMenusByIdIn(Collection<Long> ids);

    /**
     * 按主键升序查询全部角色。
     *
     * @return 角色列表
     */
    List<SysRole> findAllByOrderByIdAsc();
}
