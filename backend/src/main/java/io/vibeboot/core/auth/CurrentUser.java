package io.vibeboot.core.auth;

import java.util.Set;

/**
 * 当前已登录用户的上下文快照，包含身份、角色、权限码及计算后的数据范围。
 *
 * @param userId            用户 ID
 * @param username          登录用户名
 * @param nickname          用户昵称
 * @param deptId            所属部门 ID
 * @param roleCodes         拥有的角色编码集合
 * @param permissions       拥有的权限码集合（超级管理员包含 {@code *}）
 * @param dataScope         合并后的最大数据权限范围
 * @param accessibleDeptIds 可访问的部门 ID 集合
 */
public record CurrentUser(
        Long userId,
        String username,
        String nickname,
        Long deptId,
        Set<String> roleCodes,
        Set<String> permissions,
        DataScopeType dataScope,
        Set<Long> accessibleDeptIds
) {
    /**
     * 判断当前用户是否为超级管理员。
     *
     * @return 若拥有超级管理员角色或通配权限则返回 true
     */
    public boolean isSuperAdmin() {
        return roleCodes.contains("SUPER_ADMIN") || permissions.contains("*");
    }
}
