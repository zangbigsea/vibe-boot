package io.vibeboot.core.system.repository;

import io.vibeboot.core.system.entity.SysUser;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

/**
 * 系统用户持久化仓储接口。
 */
public interface SysUserRepository extends JpaRepository<SysUser, Long>, JpaSpecificationExecutor<SysUser> {

    /**
     * 按用户名查询用户并立即加载角色集合（用于登录认证）。
     *
     * @param username 登录用户名
     * @return 用户 Optional
     */
    @EntityGraph(attributePaths = "roles")
    Optional<SysUser> findWithRolesByUsername(String username);

    /**
     * 按用户 ID 查询用户并立即加载角色集合。
     *
     * @param id 用户 ID
     * @return 用户 Optional
     */
    @EntityGraph(attributePaths = "roles")
    Optional<SysUser> findWithRolesById(Long id);

    /**
     * 判断指定用户名是否已存在。
     *
     * @param username 登录用户名
     * @return 是否存在
     */
    boolean existsByUsername(String username);

    /**
     * 判断指定部门下是否仍存在未删除用户。
     *
     * @param deptId 部门 ID
     * @return 是否存在关联用户
     */
    boolean existsByDeptId(Long deptId);
}
