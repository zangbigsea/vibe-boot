package io.vibeboot.core.auth;

import cn.dev33.satoken.stp.StpUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.auth.captcha.LoginCaptchaService;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.audit.AuditLog;
import io.vibeboot.core.system.entity.SysMenu;
import io.vibeboot.core.system.entity.SysUser;
import io.vibeboot.core.system.repository.SysMenuRepository;
import io.vibeboot.core.system.repository.SysUserRepository;
import io.vibeboot.core.system.service.SysConfigService;
import io.vibeboot.core.system.service.SysLoginLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 认证与会话管理控制器，负责登录、登出及获取当前用户信息与动态菜单树。
 */
@RestController
@RequestMapping(value = "/api/auth", name = "认证管理模块")
@RequiredArgsConstructor
@Tag(name = "认证管理", description = "登录、登出与当前用户会话信息")
public class AuthController {

    private final SysUserRepository userRepository;
    private final SysMenuRepository menuRepository;
    private final CurrentUserService currentUserService;
    private final PasswordEncoder passwordEncoder;
    private final LoginCaptchaService captchaService;
    private final LoginLockoutService loginLockoutService;
    private final SysConfigService sysConfigService;
    private final OnlineSessionService onlineSessionService;
    private final SysLoginLogService loginLogService;

    /**
     * 账号密码登录接口：开启图像验证码时先消费单次授权凭证，校验临时锁定状态与账号密码并签发 Sa-Token 会话令牌，
     * 同时记录会话终端元数据与全链路登录安全日志。
     *
     * @param req         登录请求参数
     * @param httpRequest HTTP 请求对象
     * @return 令牌与用户摘要信息
     */
    @Anonymous
    @PostMapping(value = "/login", name = "账号密码登录")
    @Operation(summary = "账号密码登录")
    public R<LoginVO> login(@Valid @RequestBody LoginRequest req, HttpServletRequest httpRequest) {
        ClientRequestInfo clientInfo = ClientRequestInfo.from(httpRequest);
        String username = req.username().trim();
        try {
            captchaService.consumeGrantToken(httpRequest, req.captchaToken());
        } catch (BizException ex) {
            loginLogService.record(null, username, SysLoginLogService.EVENT_LOGIN,
                    SysLoginLogService.STATUS_FAILURE, clientInfo, ex.getMessage());
            throw ex;
        }
        try {
            loginLockoutService.assertNotLocked(username);
        } catch (BizException ex) {
            loginLogService.record(null, username, SysLoginLogService.EVENT_LOGIN,
                    SysLoginLogService.STATUS_LOCKED, clientInfo, ex.getMessage());
            throw ex;
        }

        SysUser user = userRepository.findWithRolesByUsername(username).orElse(null);
        if (user == null) {
            String msg = loginLockoutService.recordFailure(username);
            String status = loginLockoutService.isLocked(username)
                    ? SysLoginLogService.STATUS_LOCKED
                    : SysLoginLogService.STATUS_FAILURE;
            loginLogService.record(null, username, SysLoginLogService.EVENT_LOGIN, status, clientInfo, msg);
            throw new BizException(ErrorCode.UNAUTHORIZED, msg);
        }
        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            loginLogService.record(user.getId(), user.getUsername(), SysLoginLogService.EVENT_LOGIN,
                    SysLoginLogService.STATUS_FAILURE, clientInfo, "当前账号已被停用");
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号已被停用");
        }
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            String msg = loginLockoutService.recordFailure(username);
            String status = loginLockoutService.isLocked(username)
                    ? SysLoginLogService.STATUS_LOCKED
                    : SysLoginLogService.STATUS_FAILURE;
            loginLogService.record(user.getId(), user.getUsername(), SysLoginLogService.EVENT_LOGIN, status, clientInfo, msg);
            throw new BizException(ErrorCode.UNAUTHORIZED, msg);
        }
        loginLockoutService.clearFailure(username);
        StpUtil.login(user.getId());
        onlineSessionService.bindCurrentSessionMetadata(user, clientInfo);
        loginLogService.record(user.getId(), user.getUsername(), SysLoginLogService.EVENT_LOGIN,
                SysLoginLogService.STATUS_SUCCESS, clientInfo, "登录成功");
        String token = StpUtil.getTokenValue();
        CurrentUser currentUser = currentUserService.loadByUserId(user.getId());
        return R.ok(new LoginVO(token, currentUser.userId(), currentUser.username(), currentUser.nickname()));
    }

    /**
     * 退出当前登录会话并记录主动退出安全日志。
     *
     * @param httpRequest HTTP 请求对象
     * @return 空成功响应
     */
    @PostMapping(value = "/logout", name = "退出登录")
    @Operation(summary = "退出登录")
    public R<Void> logout(HttpServletRequest httpRequest) {
        Long userId = null;
        String username = null;
        if (StpUtil.isLogin()) {
            userId = StpUtil.getLoginIdAsLong();
            username = userRepository.findById(userId).map(SysUser::getUsername).orElse(String.valueOf(userId));
        }
        StpUtil.logout();
        if (username != null) {
            loginLogService.record(userId, username, SysLoginLogService.EVENT_LOGOUT,
                    SysLoginLogService.STATUS_SUCCESS, ClientRequestInfo.from(httpRequest), "主动退出登录");
        }
        return R.ok();
    }

    /**
     * 获取当前登录用户的资料、角色、权限码及可见菜单树。
     *
     * @return 当前用户详情与菜单树
     */
    @GetMapping(value = "/me", name = "获取当前用户与菜单")
    @Operation(summary = "获取当前登录用户信息与菜单树")
    public R<UserProfileVO> me() {
        CurrentUser user = currentUserService.getCurrentUser();
        SysUser entity = userRepository.findById(user.userId()).orElse(null);
        List<MenuNodeVO> menus = buildVisibleMenuTree(user);
        return R.ok(new UserProfileVO(
                user.userId(),
                user.username(),
                user.nickname(),
                user.deptId(),
                user.dataScope().name(),
                user.roleCodes(),
                user.permissions(),
                menus,
                entity != null ? entity.getEmail() : null,
                entity != null ? entity.getPhone() : null
        ));
    }

    /**
     * 更新当前登录用户的个人基础资料（昵称、邮箱、手机号）。
     *
     * @param req 个人资料更新请求
     * @return 更新后的当前用户信息与菜单树
     */
    @PutMapping(value = "/profile", name = "更新个人资料")
    @AuditLog("更新个人资料")
    @Transactional(rollbackFor = Exception.class)
    @Operation(summary = "更新当前登录用户个人资料")
    public R<UserProfileVO> updateProfile(@Valid @RequestBody UpdateProfileReq req) {
        CurrentUser current = currentUserService.getCurrentUser();
        SysUser user = userRepository.findById(current.userId())
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "当前用户不存在"));
        user.setNickname(req.nickname().trim());
        user.setEmail(trimToNull(req.email()));
        user.setPhone(trimToNull(req.phone()));
        userRepository.save(user);
        CurrentUser refreshed = currentUserService.loadByUserId(user.getId());
        return R.ok(new UserProfileVO(
                refreshed.userId(),
                refreshed.username(),
                refreshed.nickname(),
                refreshed.deptId(),
                refreshed.dataScope().name(),
                refreshed.roleCodes(),
                refreshed.permissions(),
                buildVisibleMenuTree(refreshed),
                user.getEmail(),
                user.getPhone()
        ));
    }

    /**
     * 修改当前登录用户的登录密码（需校验原密码且新旧密码不得相同）。
     *
     * @param req 密码修改请求
     * @return 空成功响应
     */
    @PutMapping(value = "/password", name = "修改当前用户密码")
    @AuditLog("修改登录密码")
    @Transactional(rollbackFor = Exception.class)
    @Operation(summary = "修改当前登录用户密码")
    public R<Void> changePassword(@Valid @RequestBody ChangePasswordReq req) {
        CurrentUser current = currentUserService.getCurrentUser();
        SysUser user = userRepository.findById(current.userId())
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "当前用户不存在"));
        int minLen = sysConfigService.getPasswordMinLength();
        if (req.newPassword().length() < minLen) {
            throw new BizException(ErrorCode.BAD_REQUEST, "新密码长度不能少于 " + minLen + " 位");
        }
        if (!passwordEncoder.matches(req.oldPassword(), user.getPasswordHash())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "原密码不正确");
        }
        if (passwordEncoder.matches(req.newPassword(), user.getPasswordHash())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "新密码不能与原密码相同");
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);
        return R.ok();
    }

    /** 将空白字符串归一化为 null */
    private String trimToNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim();
    }

    /**
     * 根据当前用户权限构建侧边栏可见菜单树。
     *
     * @param user 当前登录用户上下文
     * @return 树形菜单列表
     */
    private List<MenuNodeVO> buildVisibleMenuTree(CurrentUser user) {
        List<SysMenu> allMenus = menuRepository.findAllByOrderByOrderNoAscIdAsc().stream()
                .filter(m -> Boolean.TRUE.equals(m.getVisible()))
                .filter(m -> "DIR".equals(m.getType()) || "MENU".equals(m.getType()))
                .toList();

        Map<Long, List<SysMenu>> childrenMap = new HashMap<>();
        for (SysMenu menu : allMenus) {
            childrenMap.computeIfAbsent(menu.getParentId(), k -> new ArrayList<>()).add(menu);
        }
        return filterAndBuild(0L, childrenMap, user);
    }

    /**
     * 递归过滤无权限菜单与空目录并组装视图节点。
     *
     * @param parentId    父节点 ID
     * @param childrenMap 父子菜单映射表
     * @param user        当前用户上下文
     * @return 过滤后的子菜单列表
     */
    private List<MenuNodeVO> filterAndBuild(Long parentId, Map<Long, List<SysMenu>> childrenMap, CurrentUser user) {
        List<SysMenu> nodes = childrenMap.getOrDefault(parentId, List.of());
        List<MenuNodeVO> result = new ArrayList<>();
        for (SysMenu node : nodes) {
            List<MenuNodeVO> children = filterAndBuild(node.getId(), childrenMap, user);
            if ("DIR".equals(node.getType())) {
                if (!children.isEmpty()) {
                    result.add(toVO(node, children));
                }
            } else {
                boolean allowed = user.isSuperAdmin()
                        || node.getPermCode() == null
                        || node.getPermCode().isBlank()
                        || user.permissions().contains(node.getPermCode());
                if (allowed) {
                    result.add(toVO(node, children));
                }
            }
        }
        return result;
    }

    /**
     * 将菜单实体转换为前端展示节点。
     *
     * @param m        菜单实体
     * @param children 子节点列表
     * @return 菜单树节点视图对象
     */
    private MenuNodeVO toVO(SysMenu m, List<MenuNodeVO> children) {
        return new MenuNodeVO(
                m.getId(),
                m.getCode(),
                m.getTitle(),
                m.getType(),
                m.getRoutePath(),
                m.getComponent(),
                m.getIcon(),
                m.getOrderNo(),
                children
        );
    }

    /** 登录请求参数 */
    public record LoginRequest(
            @NotBlank(message = "用户名不能为空") String username,
            @NotBlank(message = "密码不能为空") String password,
            String captchaToken
    ) {
    }

    /** 登录响应结果 */
    public record LoginVO(String token, Long userId, String username, String nickname) {
    }

    /** 前端动态菜单树节点 */
    public record MenuNodeVO(
            Long id,
            String code,
            String title,
            String type,
            String routePath,
            String component,
            String icon,
            Integer orderNo,
            List<MenuNodeVO> children
    ) {
    }

    /** 个人资料更新请求参数 */
    public record UpdateProfileReq(
            @NotBlank(message = "昵称不能为空") @Size(max = 64, message = "昵称长度不能超过 64 个字符") String nickname,
            @Size(max = 120, message = "邮箱长度不能超过 120 个字符") String email,
            @Size(max = 32, message = "手机号长度不能超过 32 个字符") String phone
    ) {
    }

    /** 当前用户修改密码请求参数 */
    public record ChangePasswordReq(
            @NotBlank(message = "原密码不能为空") String oldPassword,
            @NotBlank(message = "新密码不能为空") @Size(min = 4, max = 64, message = "新密码长度须为 4-64 位") String newPassword
    ) {
    }

    /** 当前登录用户完整信息 */
    public record UserProfileVO(
            Long userId,
            String username,
            String nickname,
            Long deptId,
            String dataScope,
            Set<String> roles,
            Set<String> permissions,
            List<MenuNodeVO> menus,
            String email,
            String phone
    ) {
    }
}
