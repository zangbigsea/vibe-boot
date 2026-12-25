package io.vibeboot.core.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.auth.LoginLockoutService;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.common.PageResult;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.audit.AuditLog;
import io.vibeboot.core.system.entity.SysRole;
import io.vibeboot.core.system.entity.SysUser;
import io.vibeboot.core.system.repository.SysRoleRepository;
import io.vibeboot.core.system.repository.SysUserRepository;
import io.vibeboot.core.system.service.SysConfigService;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 系统用户管理控制器，提供用户的分页查询、新增、编辑、密码重置与逻辑删除接口。
 */
@RestController
@RequestMapping(value = "/api/system/users", name = "系统用户管理模块")
@RequiredArgsConstructor
@Tag(name = "用户管理", description = "系统用户增删改查与密码重置")
public class SysUserController {

    private final SysUserRepository userRepository;
    private final SysRoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final LoginLockoutService loginLockoutService;
    private final SysConfigService sysConfigService;

    /**
     * 分页查询用户列表，支持按用户名/昵称关键字与状态筛选。
     *
     * @param page    页码（从 1 开始）
     * @param size    每页条数
     * @param keyword 搜索关键字
     * @param status  账号状态
     * @return 用户分页结果
     */
    @GetMapping(name = "分页查询用户列表")
    @SaCheckPermission("system:user:list")
    @Transactional(readOnly = true)
    @Operation(summary = "分页查询用户列表")
    public R<PageResult<UserVO>> list(
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_STR) int page,
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_SIZE_STR) int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status
    ) {
        Specification<SysUser> spec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (StringUtils.hasText(keyword)) {
                String like = "%" + keyword.trim() + "%";
                preds.add(cb.or(cb.like(root.get("username"), like), cb.like(root.get("nickname"), like)));
            }
            if (StringUtils.hasText(status)) {
                preds.add(cb.equal(root.get("status"), status));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };
        Page<SysUser> result = userRepository.findAll(
                spec,
                PageConstants.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")))
        );
        return R.ok(PageResult.from(result.map(this::toVO)));
    }

    /**
     * 新增系统用户并分配角色。
     *
     * @param req 用户创建请求
     * @return 新增后的用户视图对象
     */
    @PostMapping(name = "新增用户")
    @SaCheckPermission("system:user:create")
    @AuditLog("新增用户")
    @Transactional
    @Operation(summary = "新增用户")
    public R<UserVO> create(@Valid @RequestBody UserCreateReq req) {
        if (userRepository.existsByUsername(req.username().trim())) {
            throw new BizException(ErrorCode.CONFLICT, "用户名已存在");
        }
        int minLen = sysConfigService.getPasswordMinLength();
        if (req.password().length() < minLen) {
            throw new BizException(ErrorCode.BAD_REQUEST, "初始密码长度不能少于 " + minLen + " 位");
        }
        SysUser user = new SysUser();
        user.setUsername(req.username().trim());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setNickname(req.nickname().trim());
        user.setDeptId(req.deptId());
        user.setEmail(req.email());
        user.setPhone(req.phone());
        user.setStatus(StringUtils.hasText(req.status()) ? req.status() : "ACTIVE");
        user.setRoles(resolveRoles(req.roleIds()));
        return R.ok(toVO(userRepository.save(user)));
    }

    /**
     * 更新指定用户的基础资料、状态与角色。
     *
     * @param id  用户 ID
     * @param req 用户更新请求
     * @return 更新后的用户视图对象
     */
    @PutMapping(value = "/{id}", name = "更新用户")
    @SaCheckPermission("system:user:update")
    @AuditLog("更新用户")
    @Transactional
    @Operation(summary = "更新用户")
    public R<UserVO> update(@PathVariable Long id, @Valid @RequestBody UserUpdateReq req) {
        SysUser user = userRepository.findWithRolesById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "用户不存在"));
        user.setNickname(req.nickname().trim());
        user.setDeptId(req.deptId());
        user.setEmail(req.email());
        user.setPhone(req.phone());
        if (StringUtils.hasText(req.status())) {
            user.setStatus(req.status());
        }
        if (req.roleIds() != null) {
            user.setRoles(resolveRoles(req.roleIds()));
        }
        SysUser saved = userRepository.save(user);
        if (StringUtils.hasText(req.status()) && !"ACTIVE".equalsIgnoreCase(req.status())) {
            StpUtil.kickout(saved.getId());
        }
        return R.ok(toVO(saved));
    }

    /**
     * 重置指定用户的登录密码。
     *
     * @param id  用户 ID
     * @param req 新密码请求体
     * @return 空成功响应
     */
    @PutMapping(value = "/{id}/reset-password", name = "重置用户密码")
    @SaCheckPermission("system:user:update")
    @AuditLog("重置用户密码")
    @Transactional
    @Operation(summary = "重置用户密码")
    public R<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordReq req) {
        int minLen = sysConfigService.getPasswordMinLength();
        if (req.newPassword().length() < minLen) {
            throw new BizException(ErrorCode.BAD_REQUEST, "新密码长度不能少于 " + minLen + " 位");
        }
        SysUser user = userRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "用户不存在"));
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);
        loginLockoutService.unlock(user.getUsername());
        return R.ok();
    }

    /**
     * 管理员手动解除指定用户的登录失败临时锁定状态。
     *
     * @param id 用户 ID
     * @return 空成功响应
     */
    @PutMapping(value = "/{id}/unlock", name = "解除用户登录锁定")
    @SaCheckPermission("system:user:update")
    @AuditLog("解除用户登录锁定")
    @Operation(summary = "解除用户登录锁定")
    public R<Void> unlock(@PathVariable Long id) {
        SysUser user = userRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "用户不存在"));
        loginLockoutService.unlock(user.getUsername());
        return R.ok();
    }

    /**
     * 逻辑删除指定用户（禁止删除内置 admin 账号）。
     *
     * @param id 用户 ID
     * @return 空成功响应
     */
    @DeleteMapping(value = "/{id}", name = "删除用户")
    @SaCheckPermission("system:user:delete")
    @AuditLog("删除用户")
    @Transactional
    @Operation(summary = "逻辑删除用户")
    public R<Void> delete(@PathVariable Long id) {
        SysUser user = userRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "用户不存在"));
        if ("admin".equalsIgnoreCase(user.getUsername())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "内置管理员账号不可删除");
        }
        user.setDeleted(true);
        userRepository.save(user);
        StpUtil.kickout(user.getId());
        return R.ok();
    }

    /**
     * 根据角色 ID 列表批量查询角色实体集合。
     *
     * @param roleIds 角色 ID 列表
     * @return 角色集合
     */
    private Set<SysRole> resolveRoles(List<Long> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) {
            return new HashSet<>();
        }
        return new HashSet<>(roleRepository.findAllById(roleIds));
    }

    /**
     * 将用户实体转换为脱敏后的前端展示视图对象。
     *
     * @param u 用户实体
     * @return 用户视图对象
     */
    private UserVO toVO(SysUser u) {
        List<Long> roleIds = u.getRoles().stream().map(SysRole::getId).toList();
        List<String> roleNames = u.getRoles().stream().map(SysRole::getName).toList();
        long lockRemaining = loginLockoutService.getLockRemainingSeconds(u.getUsername());
        return new UserVO(u.getId(), u.getUsername(), u.getNickname(), u.getDeptId(),
                u.getEmail(), u.getPhone(), u.getStatus(), roleIds, roleNames, u.getCreatedAt(),
                lockRemaining > 0, lockRemaining);
    }

    /** 新增用户请求参数 */
    public record UserCreateReq(
            @NotBlank(message = "用户名不能为空") String username,
            @NotBlank(message = "密码不能为空") String password,
            @NotBlank(message = "昵称不能为空") String nickname,
            @NotNull(message = "部门不能为空") Long deptId,
            String email,
            String phone,
            String status,
            List<Long> roleIds
    ) {
    }

    /** 更新用户请求参数 */
    public record UserUpdateReq(
            @NotBlank(message = "昵称不能为空") String nickname,
            @NotNull(message = "部门不能为空") Long deptId,
            String email,
            String phone,
            String status,
            List<Long> roleIds
    ) {
    }

    /** 重置密码请求参数 */
    public record ResetPasswordReq(
            @NotBlank(message = "新密码不能为空")
            @Size(min = 4, max = 64, message = "新密码长度须为 4-64 位")
            String newPassword
    ) {
    }

    /** 用户列表/详情脱敏视图对象 */
    public record UserVO(
            Long id,
            String username,
            String nickname,
            Long deptId,
            String email,
            String phone,
            String status,
            List<Long> roleIds,
            List<String> roleNames,
            java.time.LocalDateTime createdAt,
            boolean locked,
            long lockRemainingSeconds
    ) {
    }
}
