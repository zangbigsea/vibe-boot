package io.vibeboot.guardrails;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.vibeboot.core.auth.CurrentUser;
import io.vibeboot.core.auth.DataScopeType;
import io.vibeboot.core.bi.*;
import io.vibeboot.core.bi.entity.BiDashboardEntity;
import io.vibeboot.core.bi.entity.BiReportEntity;
import io.vibeboot.core.bi.model.DashboardSpec;
import io.vibeboot.core.bi.model.DatasetSpec;
import io.vibeboot.core.bi.model.ReportSpec;
import io.vibeboot.core.bi.repository.BiDashboardRepository;
import io.vibeboot.core.bi.repository.BiDatasetRepository;
import io.vibeboot.core.bi.repository.BiReportRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 低代码 BI 数据库配置自动化护栏测试：
 * 启动后校验数据库已初始化的启用数据集、已发布报表与已发布看板配置合法，并在 H2 数据库上逐一试跑全部组件与导出，
 * 同时覆盖衍生指标、条件聚合、按周截断粒度、交叉透视表与同环比自动推算 SQL 的跨库兼容性。
 */
@SpringBootTest
@ActiveProfiles("test")
class BiSchemaGuardrailTest {

    @Autowired
    private BiDatasetRepository datasetRepository;

    @Autowired
    private BiReportRepository reportRepository;

    @Autowired
    private BiDashboardRepository dashboardRepository;

    @Autowired
    private BiDatasetService datasetService;

    @Autowired
    private SafeQueryEngine safeQueryEngine;

    @Autowired
    private BiReportQueryService reportQueryService;

    @Autowired
    private BiExcelExporter excelExporter;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 校验所有数据库已初始化数据集、报表与看板均可在 H2 上正常解析、试跑查询与导出。
     */
    @Test
    void allDatabaseBiConfigsShouldDryRunOnH2() throws Exception {
        assertThat(datasetRepository.findAllByStatusOrderByUpdatedAtDescIdDesc("ACTIVE")).isNotEmpty();
        List<BiDashboardEntity> publishedDashboards = dashboardRepository.findAllByStatusOrderByMenuOrderAscIdAsc("PUBLISHED");
        assertThat(publishedDashboards).isNotEmpty();
        List<BiReportEntity> publishedReports = reportRepository.findAllByStatusOrderByMenuOrderAscIdAsc("PUBLISHED");
        assertThat(publishedReports).isNotEmpty();

        CurrentUser syntheticAdmin = new CurrentUser(
                1L, "admin", "系统管理员", 1L,
                Set.of("SUPER_ADMIN"), Set.of("*"), DataScopeType.ALL, Set.of()
        );

        for (BiDashboardEntity entity : publishedDashboards) {
            DashboardSpec dashboard = objectMapper.readValue(entity.getPublishedConfigJson(), DashboardSpec.class);
            for (DashboardSpec.WidgetSpec widget : dashboard.flattenDataWidgets()) {
                DatasetSpec ds = datasetService.getSpecByCode(widget.getDataset());
                assertThat(ds.getPermission()).isNotBlank();
                Object result = safeQueryEngine.executeWidgetForUser(dashboard, widget, Map.of(), syntheticAdmin);
                assertThat(result).isNotNull();
                if ("chart_monthly_trend".equals(widget.getId())) {
                    SafeQueryEngine.ChartResult chart = (SafeQueryEngine.ChartResult) result;
                    assertThat(chart.categories()).containsExactly("2026-07", "2026-08", "2026-09", "2026-10", "2026-11", "2026-12");
                }
                if ("chart_region_bar".equals(widget.getId())) {
                    SafeQueryEngine.ChartResult chart = (SafeQueryEngine.ChartResult) result;
                    assertThat(chart.categories()).contains("华东");
                    assertThat(chart.rawCategories()).contains("EAST");
                }
            }
        }

        for (BiReportEntity entity : publishedReports) {
            ReportSpec report = objectMapper.readValue(entity.getPublishedConfigJson(), ReportSpec.class);
            DatasetSpec ds = datasetService.getSpecByCode(report.getDatasetCode());
            BiReportQueryService.ReportQueryResult rptRes = reportQueryService.executeReport(
                    report, ds, new BiReportQueryService.ReportQueryReq(1, 10, Map.of(), null, null), syntheticAdmin, false
            );
            assertThat(rptRes.columns()).isNotEmpty();
            assertThat(excelExporter.exportReportXlsx(report.getTitle(), rptRes).length).isGreaterThan(100);
            assertThat(excelExporter.exportReportCsv(rptRes).length).isGreaterThan(10);
        }

        // 验证按周截断粒度与同环比推算 SQL 在 H2 上可正常执行
        DatasetSpec salesSpec = datasetService.getSpecByCode("sales_summary");
        DatasetSpec.DimensionDef weekDim = new DatasetSpec.DimensionDef();
        weekDim.setField("order_week");
        weekDim.setColumn("order_date");
        weekDim.setDateGranularity("WEEK");
        weekDim.setLabel("下单周");
        salesSpec.getDimensions().add(weekDim);

        SafeQueryEngine.DatasetPreviewResult preview = safeQueryEngine.previewDataset(
                salesSpec,
                "AGGREGATED",
                Map.of("order_date", List.of("2026-11-01", "2026-11-30")),
                "MOM",
                syntheticAdmin
        );
        assertThat(preview.kpis()).isNotEmpty();
        assertThat(preview.rows()).isNotEmpty();
        assertThat(String.valueOf(preview.rows().get(0).get("order_week"))).startsWith("2026-W");
        assertThat(String.valueOf(preview.rows().get(0).get("order_month"))).startsWith("2026-11");
    }
}
