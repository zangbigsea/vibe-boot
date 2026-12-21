package io.vibeboot.core.bi;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.auth.CurrentUserService;
import io.vibeboot.core.bi.model.ReportSpec;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.common.PageResult;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.audit.AuditLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 低代码 BI 报表管理与运行时控制器：
 * 提供报表草稿 CRUD、在线试跑预览、发布与角色授权、版本历史追溯与回滚、JSON 导入导出及运行时查询/Excel/CSV 导出。
 */
@RestController
@RequestMapping(value = "/api/bi/reports", name = "BI报表管理模块")
@RequiredArgsConstructor
@Tag(name = "BI 报表管理", description = "低代码独立报表建模、发布回滚与运行时渲染导出")
public class BiReportController {

    private final BiReportService reportService;
    private final BiPublishSupportService publishSupportService;
    private final BiExcelExporter excelExporter;
    private final CurrentUserService currentUserService;

    /**
     * 分页查询报表管理列表。
     *
     * @param page        页码（从 1 开始）
     * @param size        每页条数（默认 10，上限 100）
     * @param keyword     关键字筛选
     * @param datasetCode 数据集编码筛选
     * @param reportType  报表类型筛选
     * @param status      状态筛选
     * @return 报表分页结果
     */
    @GetMapping(name = "分页查询BI报表")
    @SaCheckPermission("bi:report:list")
    @Operation(summary = "分页查询 BI 报表列表")
    public R<PageResult<BiReportService.ReportSummaryVO>> page(
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_STR) int page,
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_SIZE_STR) int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String datasetCode,
            @RequestParam(required = false) String reportType,
            @RequestParam(required = false) String status
    ) {
        return R.ok(reportService.page(page, size, keyword, datasetCode, reportType, status));
    }

    /**
     * 查询全量报表管理简要清单。
     *
     * @return 报表摘要列表
     */
    @GetMapping(value = "/list", name = "查询报表管理清单")
    @SaCheckPermission("bi:report:list")
    @Operation(summary = "查询报表管理清单")
    public R<List<BiReportService.ReportSummaryVO>> listAll() {
        return R.ok(reportService.listAllManage());
    }

    /**
     * 查询发布授权弹窗可选角色清单。
     *
     * @return 启用角色列表
     */
    @GetMapping(value = "/roles", name = "查询报表可授权角色")
    @SaCheckPermission("bi:report:publish")
    @Operation(summary = "查询可授权角色列表")
    public R<List<BiPublishSupportService.RoleOptionVO>> listRoles() {
        return R.ok(publishSupportService.listAssignableRoles());
    }

    /**
     * 查询单个报表的完整草稿配置与授权角色。
     *
     * @param id 报表主键 ID
     * @return 报表详情
     */
    @GetMapping(value = "/{id}", name = "查询BI报表详情")
    @SaCheckPermission("bi:report:list")
    @Operation(summary = "查询 BI 报表详情")
    public R<BiReportService.ReportDetailVO> get(@PathVariable Long id) {
        return R.ok(reportService.getDetail(id));
    }

    /**
     * 新增低代码报表草稿。
     *
     * @param req 保存请求
     * @return 新增后的报表详情
     */
    @PostMapping(name = "新增BI报表")
    @SaCheckPermission("bi:report:create")
    @AuditLog("新增 BI 报表")
    @Operation(summary = "新增 BI 报表草稿")
    public R<BiReportService.ReportDetailVO> create(@Valid @RequestBody BiReportService.ReportSaveReq req) {
        return R.ok(reportService.create(req));
    }

    /**
     * 更新报表草稿配置。
     *
     * @param id  报表主键 ID
     * @param req 保存请求
     * @return 更新后的报表详情
     */
    @PutMapping(value = "/{id}", name = "更新BI报表")
    @SaCheckPermission("bi:report:update")
    @AuditLog("更新 BI 报表")
    @Operation(summary = "更新 BI 报表草稿")
    public R<BiReportService.ReportDetailVO> update(
            @PathVariable Long id,
            @Valid @RequestBody BiReportService.ReportSaveReq req
    ) {
        return R.ok(reportService.update(id, req));
    }

    /**
     * 删除报表并清理挂载菜单。
     *
     * @param id 报表主键 ID
     * @return 空响应
     */
    @DeleteMapping(value = "/{id}", name = "删除BI报表")
    @SaCheckPermission("bi:report:delete")
    @AuditLog("删除 BI 报表")
    @Operation(summary = "删除 BI 报表")
    public R<Void> delete(@PathVariable Long id) {
        reportService.delete(id);
        return R.ok();
    }

    /**
     * 复制现有报表生成新草稿。
     *
     * @param id  源报表主键 ID
     * @param req 复制参数
     * @return 新报表详情
     */
    @PostMapping(value = "/{id}/clone", name = "复制BI报表")
    @SaCheckPermission("bi:report:create")
    @AuditLog("复制 BI 报表")
    @Operation(summary = "复制 BI 报表")
    public R<BiReportService.ReportDetailVO> cloneReport(
            @PathVariable Long id,
            @Valid @RequestBody BiReportService.CloneReportReq req
    ) {
        return R.ok(reportService.cloneReport(id, req));
    }

    /**
     * 发布报表草稿并生成版本快照、挂载菜单与授权角色。
     *
     * @param id  报表主键 ID
     * @param req 发布参数
     * @return 发布后的报表详情
     */
    @PostMapping(value = "/{id}/publish", name = "发布BI报表")
    @SaCheckPermission("bi:report:publish")
    @AuditLog("发布 BI 报表")
    @Operation(summary = "发布 BI 报表并同步菜单授权")
    public R<BiReportService.ReportDetailVO> publish(
            @PathVariable Long id,
            @RequestBody BiReportService.PublishReportReq req
    ) {
        return R.ok(reportService.publish(id, req, currentUserService.getCurrentUser()));
    }

    /**
     * 下线已发布报表并卸载对应菜单。
     *
     * @param id 报表主键 ID
     * @return 下线后的报表详情
     */
    @PostMapping(value = "/{id}/offline", name = "下线BI报表")
    @SaCheckPermission("bi:report:publish")
    @AuditLog("下线 BI 报表")
    @Operation(summary = "下线 BI 报表")
    public R<BiReportService.ReportDetailVO> offline(@PathVariable Long id) {
        return R.ok(reportService.offline(id));
    }

    /**
     * 查询指定报表的发布版本快照历史。
     *
     * @param id 报表主键 ID
     * @return 版本历史列表
     */
    @GetMapping(value = "/{id}/versions", name = "查询BI报表版本历史")
    @SaCheckPermission("bi:report:list")
    @Operation(summary = "查询 BI 报表发布版本历史")
    public R<List<BiPublishSupportService.PublishVersionVO>> listVersions(@PathVariable Long id) {
        return R.ok(reportService.listVersions(id));
    }

    /**
     * 回滚报表至指定历史版本快照。
     *
     * @param id  报表主键 ID
     * @param req 回滚请求（含目标版本号）
     * @return 回滚后的报表详情
     */
    @PostMapping(value = "/{id}/rollback", name = "回滚BI报表版本")
    @SaCheckPermission("bi:report:publish")
    @AuditLog("回滚 BI 报表版本")
    @Operation(summary = "回滚 BI 报表至历史版本")
    public R<BiReportService.ReportDetailVO> rollback(
            @PathVariable Long id,
            @RequestBody RollbackReq req
    ) {
        return R.ok(reportService.rollback(id, req.versionNo(), currentUserService.getCurrentUser()));
    }

    /**
     * 导出报表草稿配置 JSON。
     *
     * @param id 报表主键 ID
     * @return JSON 文本
     */
    @GetMapping(value = "/{id}/export-json", name = "导出BI报表JSON")
    @SaCheckPermission("bi:report:list")
    @Operation(summary = "导出 BI 报表配置 JSON")
    public R<String> exportJson(@PathVariable Long id) {
        return R.ok(reportService.exportConfigJson(id));
    }

    /**
     * 通过 JSON 配置导入新建报表草稿。
     *
     * @param req 导入请求
     * @return 新建后的报表详情
     */
    @PostMapping(value = "/import-json", name = "导入BI报表JSON")
    @SaCheckPermission("bi:report:create")
    @AuditLog("导入 BI 报表配置")
    @Operation(summary = "导入 JSON 创建 BI 报表")
    public R<BiReportService.ReportDetailVO> importJson(@Valid @RequestBody BiReportService.ImportReportJsonReq req) {
        return R.ok(reportService.importConfigJson(req));
    }

    /**
     * 设计器内在线试跑未保存报表草稿。
     *
     * @param req 试跑请求
     * @return 试跑结果
     */
    @PostMapping(value = "/preview", name = "在线试跑BI报表")
    @SaCheckPermission("bi:report:list")
    @Operation(summary = "在线试跑预览报表草稿")
    public R<BiReportQueryService.ReportQueryResult> preview(@RequestBody BiReportService.ReportPreviewReq req) {
        return R.ok(reportService.previewDraft(req, currentUserService.getCurrentUser()));
    }

    /**
     * 运行时获取已发布报表定义元数据（按报表权限码动态鉴权）。
     *
     * @param code 报表编码
     * @return 已发布报表元数据
     */
    @GetMapping(value = "/runtime/{code}", name = "获取已发布报表元数据")
    @Operation(summary = "获取已发布报表元数据")
    public R<ReportSpec> getRuntimeMeta(@PathVariable String code) {
        return R.ok(reportService.getPublishedSpecWithPermCheck(code));
    }

    /**
     * 运行时分页查询已发布报表数据（自动叠加数据权限与筛选参数）。
     *
     * @param code 报表编码
     * @param req  查询参数
     * @return 报表查询结果
     */
    @PostMapping(value = "/runtime/{code}/query", name = "查询已发布报表数据")
    @Operation(summary = "分页查询已发布报表数据")
    public R<BiReportQueryService.ReportQueryResult> queryRuntime(
            @PathVariable String code,
            @RequestBody(required = false) BiReportQueryService.ReportQueryReq req
    ) {
        BiReportService.RuntimeQueryBundle bundle = reportService.queryRuntime(
                code, req, currentUserService.getCurrentUser(), false
        );
        return R.ok(bundle.result());
    }

    /**
     * 运行时导出已发布报表为 Excel (.xlsx) 或 CSV 文件流（在数据库事务外执行文件生成）。
     *
     * @param code   报表编码
     * @param format 导出格式（xlsx 或 csv，默认 xlsx）
     * @param req    筛选与排序参数
     * @return 文件下载响应
     */
    @PostMapping(value = "/runtime/{code}/export", name = "导出已发布报表文件")
    @Operation(summary = "导出已发布报表为 Excel 或 CSV")
    public ResponseEntity<byte[]> exportRuntime(
            @PathVariable String code,
            @RequestParam(defaultValue = "xlsx") String format,
            @RequestBody(required = false) BiReportQueryService.ReportQueryReq req
    ) {
        BiReportService.RuntimeQueryBundle bundle = reportService.queryRuntime(
                code, req, currentUserService.getCurrentUser(), true
        );
        HttpHeaders headers = new HttpHeaders();
        if ("csv".equalsIgnoreCase(format)) {
            byte[] csvBytes = excelExporter.exportReportCsv(bundle.result());
            headers.setContentType(MediaType.parseMediaType("text/csv;charset=UTF-8"));
            headers.setContentDisposition(ContentDisposition.attachment()
                    .filename(code + ".csv", StandardCharsets.UTF_8)
                    .build());
            return ResponseEntity.ok().headers(headers).body(csvBytes);
        }

        byte[] xlsxBytes = excelExporter.exportReportXlsx(bundle.title(), bundle.result());
        headers.setContentType(MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(code + ".xlsx", StandardCharsets.UTF_8)
                .build());
        return ResponseEntity.ok().headers(headers).body(xlsxBytes);
    }

    /** 版本回滚请求体 */
    public record RollbackReq(int versionNo) {
    }
}
