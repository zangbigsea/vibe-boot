package io.vibeboot.core.bi;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.auth.CurrentUser;
import io.vibeboot.core.auth.CurrentUserService;
import io.vibeboot.core.bi.model.DashboardSpec;
import io.vibeboot.core.bi.model.DatasetSpec;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.R;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * 声明式报表与 BI 分析统一控制器：
 * 提供看板元数据查询、组件安全取数、流式 Excel 导出及配置在线 Schema 校验接口。
 */
@RestController
@RequestMapping(value = "/api/bi", name = "声明式BI分析模块")
@RequiredArgsConstructor
@Tag(name = "声明式 BI 分析", description = "看板元数据、安全查询、Excel 导出与 Schema 校验")
public class BiController {

    private final BiRegistry biRegistry;
    private final SafeQueryEngine safeQueryEngine;
    private final BiExcelExporter excelExporter;
    private final CurrentUserService currentUserService;

    /**
     * 查询当前登录用户有权访问的 BI 看板清单。
     *
     * @return 可访问看板摘要列表
     */
    @GetMapping(value = "/dashboards", name = "查询可访问看板列表")
    @Operation(summary = "查询当前用户可访问的看板列表")
    public R<List<DashboardSummaryVO>> listDashboards() {
        CurrentUser user = currentUserService.getCurrentUser();
        List<DashboardSummaryVO> list = biRegistry.listDashboards().stream()
                .filter(d -> user.isSuperAdmin() || user.permissions().contains(d.getPermission()))
                .map(d -> new DashboardSummaryVO(d.getCode(), d.getTitle(), d.getPermission()))
                .toList();
        return R.ok(list);
    }

    /**
     * 获取指定看板的完整定义元数据（含自动解析后的数据集字段标签映射）。
     *
     * @param code 看板编码
     * @return 看板元数据
     */
    @GetMapping(value = "/dashboards/{code}", name = "获取看板完整定义")
    @Operation(summary = "获取看板完整定义与字段标签")
    public R<DashboardDetailVO> getDashboard(@PathVariable String code) {
        DashboardSpec dashboard = biRegistry.getDashboard(code);
        StpUtil.checkPermission(dashboard.getPermission());

        Map<String, Map<String, String>> datasetFieldLabels = new LinkedHashMap<>();
        for (DashboardSpec.WidgetSpec w : dashboard.getWidgets()) {
            datasetFieldLabels.computeIfAbsent(w.getDataset(), dsCode -> {
                DatasetSpec ds = biRegistry.getDataset(dsCode);
                Map<String, String> labels = new LinkedHashMap<>();
                ds.getDimensions().forEach(d -> labels.put(d.getField(), d.getLabel()));
                ds.getMetrics().forEach(m -> labels.put(m.getField(), m.getLabel()));
                return labels;
            });
        }
        return R.ok(new DashboardDetailVO(dashboard, datasetFieldLabels));
    }

    /**
     * 查询指定看板内单个组件的数据（自动校验权限、应用筛选条件并注入行级数据权限）。
     *
     * @param dashboardCode 看板编码
     * @param widgetId      组件 ID
     * @param filters       全局筛选参数
     * @return 组件渲染数据
     */
    @PostMapping(value = "/query/{dashboardCode}/{widgetId}", name = "查询看板组件数据")
    @Operation(summary = "查询看板单个组件数据")
    public R<Object> queryWidget(
            @PathVariable String dashboardCode,
            @PathVariable String widgetId,
            @RequestBody(required = false) Map<String, Object> filters
    ) {
        DashboardSpec dashboard = biRegistry.getDashboard(dashboardCode);
        StpUtil.checkPermission(dashboard.getPermission());
        DashboardSpec.WidgetSpec widget = findWidget(dashboard, widgetId);
        DatasetSpec dataset = biRegistry.getDataset(widget.getDataset());
        StpUtil.checkPermission(dataset.getPermission());

        return R.ok(safeQueryEngine.executeWidget(dashboard, widget, filters));
    }

    /**
     * 将指定表格组件数据导出为 Excel (.xlsx) 文件流。
     *
     * @param dashboardCode 看板编码
     * @param widgetId      表格组件 ID
     * @param filters       全局筛选参数
     * @return .xlsx 文件下载响应
     */
    @PostMapping(value = "/export/{dashboardCode}/{widgetId}", name = "导出报表组件Excel")
    @Operation(summary = "导出表格组件数据为 Excel")
    public ResponseEntity<byte[]> exportWidget(
            @PathVariable String dashboardCode,
            @PathVariable String widgetId,
            @RequestBody(required = false) Map<String, Object> filters
    ) {
        DashboardSpec dashboard = biRegistry.getDashboard(dashboardCode);
        StpUtil.checkPermission(dashboard.getPermission());
        DashboardSpec.WidgetSpec widget = findWidget(dashboard, widgetId);
        if (!"table".equals(widget.getType())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "仅支持对 table 类型报表组件执行 Excel 导出");
        }
        DatasetSpec dataset = biRegistry.getDataset(widget.getDataset());
        StpUtil.checkPermission(dataset.getPermission());

        SafeQueryEngine.TableResult result = (SafeQueryEngine.TableResult)
                safeQueryEngine.executeWidget(dashboard, widget, filters);
        byte[] bytes = excelExporter.export(widget.getTitle(), result);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(widget.getId() + ".xlsx", StandardCharsets.UTF_8)
                .build());
        return ResponseEntity.ok().headers(headers).body(bytes);
    }

    /**
     * 在线校验用户或 AI 编写的看板 JSON / 数据集 YAML 是否符合 Schema 规范。
     *
     * @param req 校验请求（type 为 dashboard 或 dataset）
     * @return 校验结果
     */
    @PostMapping(value = "/validate", name = "在线校验BI配置Schema")
    @SaCheckPermission("bi:studio:view")
    @Operation(summary = "在线校验 BI 配置 Schema")
    public R<BiRegistry.ValidationResult> validate(@RequestBody ValidateConfigReq req) {
        if (req == null || req.content() == null || req.content().isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "配置内容不能为空");
        }
        if ("dataset".equalsIgnoreCase(req.type())) {
            return R.ok(biRegistry.validateDatasetYaml(req.content()));
        }
        return R.ok(biRegistry.validateDashboardJson(req.content()));
    }

    /**
     * 在看板内查找指定 ID 的组件定义。
     */
    private DashboardSpec.WidgetSpec findWidget(DashboardSpec dashboard, String widgetId) {
        return dashboard.getWidgets().stream()
                .filter(w -> w.getId().equals(widgetId))
                .findFirst()
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "未找到看板组件: " + widgetId));
    }

    /** 看板摘要信息 */
    public record DashboardSummaryVO(String code, String title, String permission) {
    }

    /** 看板完整定义及数据集字段中文标签 */
    public record DashboardDetailVO(
            DashboardSpec dashboard,
            Map<String, Map<String, String>> datasetFieldLabels
    ) {
    }

    /** 在线配置校验请求体 */
    public record ValidateConfigReq(String type, String content) {
    }
}
