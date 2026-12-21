package io.vibeboot.core.bi;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.auth.CurrentUserService;
import io.vibeboot.core.bi.model.DatasetSpec;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.common.PageResult;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.audit.AuditLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 低代码 BI 数据集管理控制器：
 * 提供数据集分页查询、增删改、主库业务表/视图元数据探测、{@code safe_sql} 字段解析及在线试跑预览接口。
 */
@RestController
@RequestMapping(value = "/api/bi/datasets", name = "BI数据集管理模块")
@RequiredArgsConstructor
@Tag(name = "BI 数据集管理", description = "低代码数据集建模、元数据探测与在线试跑预览")
public class BiDatasetController {

    private final BiDatasetService datasetService;
    private final BiMetadataService metadataService;
    private final SafeQueryEngine safeQueryEngine;
    private final CurrentUserService currentUserService;

    /**
     * 分页查询数据集列表。
     *
     * @param page       页码（从 1 开始）
     * @param size       每页条数（默认 10，上限 100）
     * @param keyword    关键字筛选
     * @param sourceType 来源类型筛选
     * @param status     状态筛选
     * @return 数据集分页列表
     */
    @GetMapping(name = "分页查询BI数据集")
    @SaCheckPermission("bi:dataset:list")
    @Operation(summary = "分页查询 BI 数据集列表")
    public R<PageResult<BiDatasetService.DatasetSummaryVO>> list(
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_STR) int page,
            @RequestParam(defaultValue = PageConstants.DEFAULT_PAGE_SIZE_STR) int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String sourceType,
            @RequestParam(required = false) String status
    ) {
        return R.ok(datasetService.page(page, size, keyword, sourceType, status));
    }

    /**
     * 查询全部启用状态的数据集下拉选项（供报表与看板配置器复用）。
     *
     * @return 数据集选项列表
     */
    @GetMapping(value = "/options", name = "查询可用数据集选项")
    @SaCheckPermission("bi:dataset:list")
    @Operation(summary = "查询可用数据集选项")
    public R<List<BiDatasetService.DatasetOptionVO>> options() {
        return R.ok(datasetService.listOptions());
    }

    /**
     * 查询单个数据集的完整建模配置。
     *
     * @param id 数据集主键 ID
     * @return 数据集详情
     */
    @GetMapping(value = "/{id}", name = "查询BI数据集详情")
    @SaCheckPermission("bi:dataset:list")
    @Operation(summary = "查询 BI 数据集详情")
    public R<BiDatasetService.DatasetDetailVO> get(@PathVariable Long id) {
        return R.ok(datasetService.getById(id));
    }

    /**
     * 新增低代码数据集。
     *
     * @param req 数据集保存请求
     * @return 新增后的数据集详情
     */
    @PostMapping(name = "新增BI数据集")
    @SaCheckPermission("bi:dataset:create")
    @AuditLog("新增 BI 数据集")
    @Operation(summary = "新增 BI 数据集")
    public R<BiDatasetService.DatasetDetailVO> create(@Valid @RequestBody BiDatasetService.DatasetSaveReq req) {
        return R.ok(datasetService.create(req));
    }

    /**
     * 修改低代码数据集。
     *
     * @param id  数据集主键 ID
     * @param req 数据集保存请求
     * @return 更新后的数据集详情
     */
    @PutMapping(value = "/{id}", name = "更新BI数据集")
    @SaCheckPermission("bi:dataset:update")
    @AuditLog("更新 BI 数据集")
    @Operation(summary = "更新 BI 数据集")
    public R<BiDatasetService.DatasetDetailVO> update(
            @PathVariable Long id,
            @Valid @RequestBody BiDatasetService.DatasetSaveReq req
    ) {
        return R.ok(datasetService.update(id, req));
    }

    /**
     * 删除低代码数据集。
     *
     * @param id 数据集主键 ID
     * @return 空响应
     */
    @DeleteMapping(value = "/{id}", name = "删除BI数据集")
    @SaCheckPermission("bi:dataset:delete")
    @AuditLog("删除 BI 数据集")
    @Operation(summary = "删除 BI 数据集")
    public R<Void> delete(@PathVariable Long id) {
        datasetService.delete(id);
        return R.ok();
    }

    /**
     * 扫描当前系统主库允许建模的业务表与视图列表（自动屏蔽敏感表）。
     *
     * @return 业务表/视图列表
     */
    @GetMapping(value = "/meta/tables", name = "探测主库业务表清单")
    @SaCheckPermission("bi:dataset:list")
    @Operation(summary = "探测主库业务表与视图")
    public R<List<BiMetadataService.TableMetaVO>> listTables() {
        return R.ok(metadataService.listBusinessTables());
    }

    /**
     * 读取指定业务表或视图的列信息及推荐建模角色。
     *
     * @param tableName 业务表或视图名称
     * @return 列元数据列表
     */
    @GetMapping(value = "/meta/tables/{tableName}/columns", name = "探测数据表列结构")
    @SaCheckPermission("bi:dataset:list")
    @Operation(summary = "探测指定数据表的列元数据")
    public R<List<BiMetadataService.ColumnMetaVO>> listTableColumns(@PathVariable String tableName) {
        return R.ok(metadataService.listTableColumns(tableName));
    }

    /**
     * 校验 {@code safe_sql} 语句并探测输出字段元数据。
     *
     * @param req SQL 探测请求
     * @return 输出字段元数据列表
     */
    @PostMapping(value = "/meta/inspect-sql", name = "解析安全SQL输出字段")
    @SaCheckPermission("bi:dataset:preview")
    @Operation(summary = "校验并解析 safe_sql 输出字段")
    public R<List<BiMetadataService.ColumnMetaVO>> inspectSql(@RequestBody InspectSqlReq req) {
        return R.ok(metadataService.inspectSqlColumns(req != null ? req.sql() : null, req != null ? req.sqlParams() : List.of()));
    }

    /**
     * 在线试跑数据集配置（支持未保存草稿实时预览前 20 条原始明细或聚合与同环比结果）。
     *
     * @param req 试跑请求
     * @return 试跑预览结果
     */
    @PostMapping(value = "/preview", name = "在线试跑BI数据集")
    @SaCheckPermission("bi:dataset:preview")
    @Operation(summary = "在线试跑数据集配置预览")
    public R<SafeQueryEngine.DatasetPreviewResult> preview(@RequestBody DatasetPreviewReq req) {
        DatasetSpec spec = datasetService.validateAndToSpec(req.dataset());
        String mode = req.mode() != null ? req.mode() : "AGGREGATED";
        return R.ok(safeQueryEngine.previewDataset(
                spec,
                mode,
                req.filters(),
                req.compareType(),
                currentUserService.getCurrentUser()
        ));
    }

    /** SQL 探测请求体 */
    public record InspectSqlReq(String sql, List<DatasetSpec.SqlParamDef> sqlParams) {
    }

    /** 数据集试跑预览请求体 */
    public record DatasetPreviewReq(
            BiDatasetService.DatasetSaveReq dataset,
            String mode,
            String compareType,
            Map<String, Object> filters
    ) {
    }
}
