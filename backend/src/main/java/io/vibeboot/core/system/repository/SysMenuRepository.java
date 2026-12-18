package io.vibeboot.core.system.repository;

import io.vibeboot.core.system.entity.SysMenu;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    /**
     * 判断指定菜单唯一编码是否已存在。
     *
     * @param code 菜单编码
     * @return 是否存在
     */
    boolean existsByCode(String code);

    /**
     * 判断除指定主键外是否存在相同菜单唯一编码。
     *
     * @param code 菜单编码
     * @param id   排除的菜单 ID
     * @return 是否存在
     */
    boolean existsByCodeAndIdNot(String code, Long id);

    /**
     * 判断指定父级节点下是否存在子菜单或按钮权限。
     *
     * @param parentId 父级菜单 ID
     * @return 是否存在子节点
     */
    boolean existsByParentId(Long parentId);

    /**
     * 清理角色与菜单关联表中指定菜单的绑定关系（防止软删除后角色抓取触发实体不存在异常）。
     *
     * @param menuId 菜单 ID
     */
    @Modifying
    @Query(value = "DELETE FROM sys_role_menu WHERE menu_id = :menuId", nativeQuery = true)
    void deleteRoleMenuBindings(@Param("menuId") Long menuId);
}
