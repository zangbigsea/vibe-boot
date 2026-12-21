package io.vibeboot.core.bi;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.auth.CurrentUserService;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.common.PageResult;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.audit.AuditLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 低代码 BI 看板管理控制器：
 * 提供看板草稿 CRUD、画布单组件实时预览、发布与角色授权、版本历史回滚、复制及 JSON 导入导出接口。
 */
@RestController
@RequestMapping(value = "/api/bi/dashboards/manage", name = "BI看板管理模块")
@RequiredArgsConstructor
@Tag(name = "BI 看板管理", description = "三栏可视化看板建模、发布回滚与授权管理")
public class BiDashboardController {

    private final BiDashboardService dashboardService;
    private final BiPublishSupportService publishSupportService;
    private final CurrentUserService currentUserService;

    /**
     * 分页查询看板管理列表。
     *
     * @param page    页码（从 1 开始）
     * @param size    每页条数（默认 10，上限 100）
     * @param keyword 关键字筛选
     * @param theme   主题模式筛选
     * @param status  发布状态筛选
     * @return 看板分页列表
     */
    @GetMapping(name = "分页查询BI看板")
    @SaCheckPermission("bi:dashboard:list")
    @Operation(summary = "分页查询 BI 看板列表")
    public R<PageResult<BiDashboardService.DashboardSummaryVO>> page(
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_STR) int page,
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_SIZE_STR) int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String theme,
            @RequestParam(required = false) String status
    ) {
        return R.ok(dashboardService.page(page, size, keyword, theme, status));
    }

    /**
     * 查询发布授权弹窗可选角色清单。
     *
     * @return 启用角色选项列表
     */
    @GetMapping(value = "/roles", name = "查询看板可授权角色")
    @SaCheckPermission("bi:dashboard:publish")
    @Operation(summary = "查询可授权角色列表")
    public R<List<BiPublishSupportService.RoleOptionVO>> listRoles() {
        return R.ok(publishSupportService.listAssignableRoles());
    }

    /**
     * 查询已发布报表清单（供嵌入报表与下钻配置选择）。
     *
     * @return 已发布报表选项列表
     */
    @GetMapping(value = "/published-reports", name = "查询已发布报表选项")
    @SaCheckPermission("bi:dashboard:list")
    @Operation(summary = "查询已发布报表选项列表")
    public R<List<BiDashboardService.PublishedReportOptionVO>> listPublishedReports() {
        return R.ok(dashboardService.listPublishedReports());
    }

    /**
     * 查询单个看板的完整草稿配置与授权角色。
     *
     * @param id 看板主键 ID
     * @return 看板详情
     */
    @GetMapping(value = "/{id}", name = "查询BI看板详情")
    @SaCheckPermission("bi:dashboard:list")
    @Operation(summary = "查询 BI 看板详情")
    public R<BiDashboardService.DashboardDetailManageVO> get(@PathVariable Long id) {
        return R.ok(dashboardService.getDetail(id));
    }

    /**
     * 新增看板草稿。
     *
     * @param req 保存请求
     * @return 新增后的看板详情
     */
    @PostMapping(name = "新增BI看板")
    @SaCheckPermission("bi:dashboard:create")
    @AuditLog("新增 BI 看板")
    @Operation(summary = "新增 BI 看板草稿")
    public R<BiDashboardService.DashboardDetailManageVO> create(@Valid @RequestBody BiDashboardService.DashboardSaveReq req) {
        return R.ok(dashboardService.create(req));
    }

    /**
     * 更新看板草稿配置。
     *
     * @param id  看板主键 ID
     * @param req 保存请求
     * @return 更新后的看板详情
     */
    @PutMapping(value = "/{id}", name = "更新BI看板")
    @SaCheckPermission("bi:dashboard:update")
    @AuditLog("更新 BI 看板")
    @Operation(summary = "更新 BI 看板草稿")
    public R<BiDashboardService.DashboardDetailManageVO> update(
            @PathVariable Long id,
            @Valid @RequestBody BiDashboardService.DashboardSaveReq req
    ) {
        return R.ok(dashboardService.update(id, req));
    }

    /**
     * 删除看板并清理挂载菜单。
     *
     * @param id 看板主键 ID
     * @return 空响应
     */
    @DeleteMapping(value = "/{id}", name = "删除BI看板")
    @SaCheckPermission("bi:dashboard:delete")
    @AuditLog("删除 BI 看板")
    @Operation(summary = "删除 BI 看板")
    public R<Void> delete(@PathVariable Long id) {
        dashboardService.delete(id);
        return R.ok();
    }

    /**
     * 复制现有看板生成新草稿。
     *
     * @param id  源看板主键 ID
     * @param req 复制参数
     * @return 新看板详情
     */
    @PostMapping(value = "/{id}/clone", name = "复制BI看板")
    @SaCheckPermission("bi:dashboard:create")
    @AuditLog("复制 BI 看板")
    @Operation(summary = "复制 BI 看板")
    public R<BiDashboardService.DashboardDetailManageVO> cloneDashboard(
            @PathVariable Long id,
            @Valid @RequestBody BiDashboardService.CloneDashboardReq req
    ) {
        return R.ok(dashboardService.cloneDashboard(id, req));
    }

    /**
     * 发布看板草稿并生成版本快照、挂载菜单与授权角色。
     *
     * @param id  看板主键 ID
     * @param req 发布参数
     * @return 发布后的看板详情
     */
    @PostMapping(value = "/{id}/publish", name = "发布BI看板")
    @SaCheckPermission("bi:dashboard:publish")
    @AuditLog("发布 BI 看板")
    @Operation(summary = "发布 BI 看板并同步菜单授权")
    public R<BiDashboardService.DashboardDetailManageVO> publish(
            @PathVariable Long id,
            @RequestBody BiDashboardService.PublishDashboardReq req
    ) {
        return R.ok(dashboardService.publish(id, req, currentUserService.getCurrentUser()));
    }

    /**
     * 下线已发布看板并卸载菜单。
     *
     * @param id 看板主键 ID
     * @return 下线后的看板详情
     */
    @PostMapping(value = "/{id}/offline", name = "下线BI看板")
    @SaCheckPermission("bi:dashboard:publish")
    @AuditLog("下线 BI 看板")
    @Operation(summary = "下线 BI 看板")
    public R<BiDashboardService.DashboardDetailManageVO> offline(@PathVariable Long id) {
        return R.ok(dashboardService.offline(id));
    }

    /**
     * 查询看板发布版本历史快照。
     *
     * @param id 看板主键 ID
     * @return 版本快照列表
     */
    @GetMapping(value = "/{id}/versions", name = "查询BI看板版本历史")
    @SaCheckPermission("bi:dashboard:list")
    @Operation(summary = "查询 BI 看板发布版本历史")
    public R<List<BiPublishSupportService.PublishVersionVO>> listVersions(@PathVariable Long id) {
        return R.ok(dashboardService.listVersions(id));
    }

    /**
     * 回滚看板至指定历史版本快照。
     *
     * @param id  看板主键 ID
     * @param req 目标版本号请求
     * @return 回滚后的看板详情
     */
    @PostMapping(value = "/{id}/rollback", name = "回滚BI看板版本")
    @SaCheckPermission("bi:dashboard:publish")
    @AuditLog("回滚 BI 看板版本")
    @Operation(summary = "回滚 BI 看板至历史版本")
    public R<BiDashboardService.DashboardDetailManageVO> rollback(
            @PathVariable Long id,
            @RequestBody RollbackReq req
    ) {
        return R.ok(dashboardService.rollback(id, req.versionNo(), currentUserService.getCurrentUser()));
    }

    /**
     * 导出看板草稿配置 JSON。
     *
     * @param id 看板主键 ID
     * @return JSON 字符串
     */
    @GetMapping(value = "/{id}/export-json", name = "导出BI看板JSON")
    @SaCheckPermission("bi:dashboard:list")
    @Operation(summary = "导出 BI 看板配置 JSON")
    public R<String> exportJson(@PathVariable Long id) {
        return R.ok(dashboardService.exportConfigJson(id));
    }

    /**
     * 导入 JSON 创建新看板草稿。
     *
     * @param req 导入请求
     * @return 新建后的看板详情
     */
    @PostMapping(value = "/import-json", name = "导入BI看板JSON")
    @SaCheckPermission("bi:dashboard:create")
    @AuditLog("导入 BI 看板配置")
    @Operation(summary = "导入 JSON 创建 BI 看板")
    public R<BiDashboardService.DashboardDetailManageVO> importJson(@Valid @RequestBody BiDashboardService.ImportDashboardJsonReq req) {
        return R.ok(dashboardService.importConfigJson(req));
    }

    /**
     * 设计器画布单组件实时预览取数。
     *
     * @param req 组件预览请求
     * @return 组件渲染数据
     */
    @PostMapping(value = "/preview-widget", name = "预览看板组件数据")
    @SaCheckPermission("bi:dashboard:list")
    @Operation(summary = "设计器画布实时预览单个组件")
    public R<Object> previewWidget(@RequestBody BiDashboardService.PreviewWidgetReq req) {
        return R.ok(dashboardService.previewWidget(req, currentUserService.getCurrentUser()));
    }

    /** 版本回滚请求体 */
    public record RollbackReq(int versionNo) {
    }
}
