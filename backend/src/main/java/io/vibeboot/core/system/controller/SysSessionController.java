package io.vibeboot.core.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.auth.ClientRequestInfo;
import io.vibeboot.core.auth.OnlineSessionService;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.common.PageResult;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.audit.AuditLog;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 在线会话监控与强制下线管理控制器（绝不返回原始 Token，仅暴露不可逆摘要与脱敏令牌）。
 */
@RestController
@RequestMapping(value = "/api/system/sessions", name = "在线会话管理模块")
@RequiredArgsConstructor
@Tag(name = "在线会话", description = "在线登录会话监控与强制下线")
public class SysSessionController {

    private final OnlineSessionService onlineSessionService;

    /**
     * 分页查询当前在线登录会话，支持按用户名、昵称、部门、IP 与终端环境关键字筛选。
     *
     * @param page    页码（从 1 开始）
     * @param size    每页条数（默认 10，上限 100）
     * @param keyword 搜索关键字
     * @return 在线会话分页结果
     */
    @GetMapping(name = "分页查询在线会话")
    @SaCheckPermission("system:session:list")
    @Operation(summary = "分页查询在线会话")
    public R<PageResult<OnlineSessionService.OnlineSessionVO>> list(
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_STR) int page,
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_SIZE_STR) int size,
            @RequestParam(required = false) String keyword
    ) {
        return R.ok(onlineSessionService.listOnlineSessions(page, size, keyword));
    }

    /**
     * 强制下线指定的单个在线会话。
     *
     * @param sessionId   会话摘要 ID
     * @param httpRequest HTTP 请求对象
     * @return 空成功响应
     */
    @DeleteMapping(value = "/{sessionId}", name = "强制下线指定会话")
    @SaCheckPermission("system:session:kickout")
    @AuditLog("强制下线在线会话")
    @Operation(summary = "强制下线指定在线会话")
    public R<Void> kickoutSession(@PathVariable String sessionId, HttpServletRequest httpRequest) {
        onlineSessionService.kickoutBySessionId(sessionId, ClientRequestInfo.from(httpRequest));
        return R.ok();
    }

    /**
     * 强制下线指定用户的全部在线会话。
     *
     * @param userId      目标用户 ID
     * @param httpRequest HTTP 请求对象
     * @return 空成功响应
     */
    @DeleteMapping(value = "/user/{userId}", name = "强制下线用户全部会话")
    @SaCheckPermission("system:session:kickout")
    @AuditLog("强制下线用户全部会话")
    @Operation(summary = "强制下线指定用户的全部在线会话")
    public R<Void> kickoutUser(@PathVariable Long userId, HttpServletRequest httpRequest) {
        onlineSessionService.kickoutByUserId(userId, ClientRequestInfo.from(httpRequest));
        return R.ok();
    }
}
