package io.vibeboot.core.bi;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.auth.CurrentUser;
import io.vibeboot.core.auth.CurrentUserService;
import io.vibeboot.core.bi.entity.BiDashboardEntity;
import io.vibeboot.core.bi.model.DashboardSpec;
import io.vibeboot.core.bi.model.DatasetSpec;
import io.vibeboot.core.bi.repository.BiDashboardRepository;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.R;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 低代码 BI 运行时渲染与管理入口控制器：
 * 提供已发布看板元数据查询、安全组件取数、流式 Excel 导出及报表/看板清单查询接口。
 */
@RestController
@RequestMapping(value = "/api/bi", name = "低代码BI分析模块")
@RequiredArgsConstructor
@Tag(name = "低代码 BI 分析", description = "已发布看板渲染、安全查询、Excel 导出与管理列表")
public class BiController {

    private final BiDashboardRepository dashboardRepository;
    private final BiDatasetService datasetService;
    private final SafeQueryEngine safeQueryEngine;
    private final BiExcelExporter excelExporter;
    private final CurrentUserService currentUserService;
    private final ObjectMapper objectMapper;

    /**
     * 查询当前登录用户有权访问的已发布 BI 看板清单。
     *
     * @return 可访问看板摘要列表
     */
    @GetMapping(value = "/dashboards", name = "查询可访问看板列表")
    @Transactional(readOnly = true)
    @Operation(summary = "查询当前用户可访问的已发布看板列表")
    public R<List<DashboardSummaryVO>> listDashboards() {
        CurrentUser user = currentUserService.getCurrentUser();
        List<DashboardSummaryVO> list = dashboardRepository.findAllByStatusOrderByMenuOrderAscIdAsc("PUBLISHED").stream()
                .filter(d -> user.isSuperAdmin() || user.permissions().contains(d.getPermission()))
                .map(d -> new DashboardSummaryVO(d.getCode(), d.getTitle(), d.getPermission()))
                .toList();
        return R.ok(list);
    }

    /**
     * 查询后台「看板管理」页面的全部看板定义列表（含草稿、已发布与版本号）。
     *
     * @return 看板管理列表
     */
    @GetMapping(value = "/dashboards/manage-list", name = "查询看板管理清单")
    @SaCheckPermission("bi:dashboard:list")
    @Transactional(readOnly = true)
    @Operation(summary = "查询看板管理清单")
    public R<List<DashboardManageVO>> listManageDashboards() {
        List<DashboardManageVO> list = dashboardRepository.findAllByOrderByMenuOrderAscIdAsc().stream()
                .map(d -> new DashboardManageVO(
                        d.getId(),
                        d.getCode(),
                        d.getTitle(),
                        d.getDescription(),
                        d.getPermission(),
                        d.getTheme(),
                        d.getStatus(),
                        d.getCurrentVersion(),
                        Boolean.TRUE.equals(d.getMountMenu()),
                        d.getPublishedAt(),
                        d.getUpdatedAt()
                ))
                .toList();
        return R.ok(list);
    }

    /**
     * 获取指定已发布看板的完整定义元数据（含自动解析后的数据集字段标签映射）。
     *
     * @param code 看板编码
     * @return 看板元数据
     */
    @GetMapping(value = "/dashboards/{code}", name = "获取看板完整定义")
    @Transactional(readOnly = true)
    @Operation(summary = "获取已发布看板完整定义与字段标签")
    public R<DashboardDetailVO> getDashboard(@PathVariable String code) {
        DashboardSpec dashboard = loadPublishedDashboardSpec(code);
        StpUtil.checkPermission(dashboard.getPermission());

        Map<String, Map<String, String>> datasetFieldLabels = new LinkedHashMap<>();
        for (DashboardSpec.WidgetSpec w : dashboard.getWidgets()) {
            if (w.getDataset() == null || w.getDataset().isBlank()) {
                continue;
            }
            datasetFieldLabels.computeIfAbsent(w.getDataset(), dsCode -> {
                DatasetSpec ds = datasetService.getSpecByCode(dsCode);
                Map<String, String> labels = new LinkedHashMap<>();
                ds.getDimensions().forEach(d -> labels.put(d.getField(), d.getLabel()));
                ds.getMetrics().forEach(m -> labels.put(m.getField(), m.getLabel()));
                return labels;
            });
        }
        return R.ok(new DashboardDetailVO(dashboard, datasetFieldLabels));
    }

    /**
     * 查询指定已发布看板内单个组件的数据（自动校验权限、应用筛选条件并注入行级数据权限）。
     *
     * @param dashboardCode 看板编码
     * @param widgetId      组件 ID
     * @param filters       全局筛选参数
     * @return 组件渲染数据
     */
    @PostMapping(value = "/query/{dashboardCode}/{widgetId}", name = "查询看板组件数据")
    @Transactional(readOnly = true)
    @Operation(summary = "查询看板单个组件数据")
    public R<Object> queryWidget(
            @PathVariable String dashboardCode,
            @PathVariable String widgetId,
            @RequestBody(required = false) Map<String, Object> filters
    ) {
        DashboardSpec dashboard = loadPublishedDashboardSpec(dashboardCode);
        StpUtil.checkPermission(dashboard.getPermission());
        DashboardSpec.WidgetSpec widget = findWidget(dashboard, widgetId);
        DatasetSpec dataset = datasetService.getSpecByCode(widget.getDataset());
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
        DashboardSpec dashboard = loadPublishedDashboardSpec(dashboardCode);
        StpUtil.checkPermission(dashboard.getPermission());
        DashboardSpec.WidgetSpec widget = findWidget(dashboard, widgetId);
        if (!"table".equals(widget.getType())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "仅支持对 table 类型报表组件执行 Excel 导出");
        }
        DatasetSpec dataset = datasetService.getSpecByCode(widget.getDataset());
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

    private DashboardSpec loadPublishedDashboardSpec(String code) {
        BiDashboardEntity entity = dashboardRepository.findByCode(code)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "看板不存在: " + code));
        if (!"PUBLISHED".equalsIgnoreCase(entity.getStatus()) || entity.getPublishedConfigJson() == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "看板尚未发布或已下线: " + code);
        }
        try {
            DashboardSpec spec = objectMapper.readValue(entity.getPublishedConfigJson(), DashboardSpec.class);
            spec.setCode(entity.getCode());
            spec.setTitle(entity.getTitle());
            spec.setPermission(entity.getPermission());
            spec.setTheme(entity.getTheme());
            return spec;
        } catch (JsonProcessingException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "解析看板配置失败", e.getMessage());
        }
    }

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

    /** 看板管理列表视图对象 */
    public record DashboardManageVO(
            Long id,
            String code,
            String title,
            String description,
            String permission,
            String theme,
            String status,
            Integer currentVersion,
            boolean mountMenu,
            LocalDateTime publishedAt,
            LocalDateTime updatedAt
    ) {
    }
}
