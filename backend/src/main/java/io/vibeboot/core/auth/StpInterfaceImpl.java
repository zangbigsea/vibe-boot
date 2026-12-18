package io.vibeboot.core.auth;

import cn.dev33.satoken.stp.StpInterface;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Sa-Token 权限与角色数据源实现，为 {@code @SaCheckPermission} 与 {@code @SaCheckRole} 提供动态校验数据。
 */
@Component
@RequiredArgsConstructor
public class StpInterfaceImpl implements StpInterface {

    private final CurrentUserService currentUserService;

    /**
     * 查询指定账号拥有的权限码集合。
     *
     * @param loginId   登录用户 ID
     * @param loginType 账号体系标识
     * @return 权限码列表
     */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        long userId = Long.parseLong(String.valueOf(loginId));
        return new ArrayList<>(currentUserService.loadByUserId(userId).permissions());
    }

    /**
     * 查询指定账号拥有的角色编码集合。
     *
     * @param loginId   登录用户 ID
     * @param loginType 账号体系标识
     * @return 角色编码列表
     */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        long userId = Long.parseLong(String.valueOf(loginId));
        return new ArrayList<>(currentUserService.loadByUserId(userId).roleCodes());
    }
}
