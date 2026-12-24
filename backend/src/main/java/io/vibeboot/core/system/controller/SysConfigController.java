package io.vibeboot.core.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.auth.Anonymous;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.common.PageResult;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.audit.AuditLog;
import io.vibeboot.core.system.service.SysConfigService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 系统参数配置控制器：
 * 提供匿名公开站点配置读取、管理员分页检索、增删改与 Caffeine 缓存手动刷新接口。
 */
@RestController
@RequestMapping(value = "/api/system/configs", name = "系统参数配置模块")
@RequiredArgsConstructor
@Tag(name = "系统参数配置", description = "动态站点参数、安全策略与缓存管理")
public class SysConfigController {

    private final SysConfigService configService;

    /**
     * 获取允许匿名访问的公开站点参数（如系统名称与副标题）。
     *
     * @return 公开参数键值对
     */
    @Anonymous
    @GetMapping(value = "/public", name = "获取公开站点配置")
    @Operation(summary = "获取公开站点配置（免登录）")
    public R<Map<String, String>> publicConfigs() {
        return R.ok(configService.getPublicConfigs());
    }

    /**
     * 分页查询系统参数列表。
     *
     * @param page        页码（从 1 开始）
     * @param size        每页条数
     * @param keyword     关键字（键名/名称/说明）
     * @param configGroup 参数分组筛选
     * @return 参数分页结果
     */
    @GetMapping(name = "分页查询系统参数")
    @SaCheckPermission("system:config:list")
    @Operation(summary = "分页查询系统参数")
    public R<PageResult<SysConfigService.ConfigVO>> list(
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_STR) int page,
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_SIZE_STR) int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String configGroup
    ) {
        return R.ok(configService.list(page, size, keyword, configGroup));
    }

    /**
     * 新增自定义系统参数。
     *
     * @param req 参数保存请求
     * @return 新增后的参数视图对象
     */
    @PostMapping(name = "新增系统参数")
    @SaCheckPermission("system:config:create")
    @AuditLog("新增系统参数")
    @Operation(summary = "新增系统参数")
    public R<SysConfigService.ConfigVO> create(@Valid @RequestBody SysConfigService.ConfigSaveReq req) {
        return R.ok(configService.create(req));
    }

    /**
     * 修改指定系统参数并实时失效缓存。
     *
     * @param id  参数主键 ID
     * @param req 参数保存请求
     * @return 更新后的参数视图对象
     */
    @PutMapping(value = "/{id}", name = "修改系统参数")
    @SaCheckPermission("system:config:update")
    @AuditLog("修改系统参数")
    @Operation(summary = "修改系统参数")
    public R<SysConfigService.ConfigVO> update(
            @PathVariable Long id,
            @Valid @RequestBody SysConfigService.ConfigSaveReq req
    ) {
        return R.ok(configService.update(id, req));
    }

    /**
     * 逻辑删除自定义系统参数（内置参数受保护不可删）。
     *
     * @param id 参数主键 ID
     * @return 空成功响应
     */
    @DeleteMapping(value = "/{id}", name = "删除系统参数")
    @SaCheckPermission("system:config:delete")
    @AuditLog("删除系统参数")
    @Operation(summary = "删除系统参数")
    public R<Void> delete(@PathVariable Long id) {
        configService.delete(id);
        return R.ok();
    }

    /**
     * 手动刷新全部系统参数内存缓存。
     *
     * @return 空成功响应
     */
    @PostMapping(value = "/refresh-cache", name = "刷新系统参数缓存")
    @SaCheckPermission("system:config:update")
    @AuditLog("刷新系统参数缓存")
    @Operation(summary = "刷新系统参数缓存")
    public R<Void> refreshCache() {
        configService.refreshCache();
        return R.ok();
    }
}
