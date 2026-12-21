package io.vibeboot.core.bi;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.vibeboot.core.bi.entity.BiDashboardEntity;
import io.vibeboot.core.bi.entity.BiDatasetEntity;
import io.vibeboot.core.bi.entity.BiPublishVersionEntity;
import io.vibeboot.core.bi.entity.BiReportEntity;
import io.vibeboot.core.bi.model.DashboardSpec;
import io.vibeboot.core.bi.model.DatasetSpec;
import io.vibeboot.core.bi.model.ReportSpec;
import io.vibeboot.core.bi.repository.BiDashboardRepository;
import io.vibeboot.core.bi.repository.BiDatasetRepository;
import io.vibeboot.core.bi.repository.BiPublishVersionRepository;
import io.vibeboot.core.bi.repository.BiReportRepository;
import io.vibeboot.core.system.entity.SysMenu;
import io.vibeboot.core.system.repository.SysMenuRepository;
import io.vibeboot.core.system.repository.SysRoleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 低代码 BI 平台启动引导器（优先级 Order=3）：
 * 1. 幂等初始化「数据分析」（面向业务浏览）与「BI 设计中心」（数据集管理 / 报表管理 / 看板管理）双一级菜单目录；
 * 2. 清理旧版静态文本校验台菜单 {@code bi_studio}；
 * 3. 幂等写入开箱演示数据集（{@code sales_summary}）、示范报表（{@code sales_detail_report}）与示范看板（{@code sales_overview}）及版本快照。
 */
@Slf4j
@Component
@Order(3)
@RequiredArgsConstructor
public class BiBootstrapRunner implements ApplicationRunner {

    private final SysMenuRepository menuRepository;
    private final SysRoleRepository roleRepository;
    private final BiDatasetRepository datasetRepository;
    private final BiReportRepository reportRepository;
    private final BiDashboardRepository dashboardRepository;
    private final BiPublishVersionRepository versionRepository;
    private final BiDatasetService datasetService;
    private final ObjectMapper objectMapper;

    /**
     * 启动时幂等初始化 BI 目录树、权限按钮与开箱演示数据。
     *
     * @param args 启动参数
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void run(ApplicationArguments args) {
        cleanupLegacyStudioMenu();

        List<SysMenu> superAdminMenus = new ArrayList<>();
        List<SysMenu> businessUserMenus = new ArrayList<>();

        // 1. 「数据分析」一级目录（仅展示已发布挂菜单的看板与报表）
        boolean isNewBiDir = menuRepository.findByCode("bi").isEmpty();
        SysMenu biDir = ensureMenu(
                0L, "bi", "数据分析", "DIR", "/bi", null, "DataAnalysis", null, 30, true
        );
        superAdminMenus.add(biDir);
        if (isNewBiDir) {
            businessUserMenus.add(biDir);
        }

        // 2. 「BI 设计中心」一级目录（数据集管理 / 报表管理 / 看板管理）
        SysMenu designDir = ensureMenu(
                0L, "bi_studio_dir", "BI 设计中心", "DIR", "/bi-design", null, "MagicStick", null, 35, true
        );
        superAdminMenus.add(designDir);

        SysMenu dsMenu = ensureMenu(
                designDir.getId(), "bi_datasets", "数据集管理", "MENU",
                "/bi-design/datasets", "core/bi/BiDatasetManageView", "Coin", "bi:dataset:list", 10, true
        );
        superAdminMenus.add(dsMenu);
        superAdminMenus.add(ensureButton(dsMenu.getId(), "bi_dataset_create", "新增数据集", "bi:dataset:create", 1));
        superAdminMenus.add(ensureButton(dsMenu.getId(), "bi_dataset_update", "编辑数据集", "bi:dataset:update", 2));
        superAdminMenus.add(ensureButton(dsMenu.getId(), "bi_dataset_delete", "删除数据集", "bi:dataset:delete", 3));
        superAdminMenus.add(ensureButton(dsMenu.getId(), "bi_dataset_preview", "试跑数据集", "bi:dataset:preview", 4));

        SysMenu reportMenu = ensureMenu(
                designDir.getId(), "bi_reports", "报表管理", "MENU",
                "/bi-design/reports", "core/bi/BiReportManageView", "Document", "bi:report:list", 20, true
        );
        superAdminMenus.add(reportMenu);
        superAdminMenus.add(ensureButton(reportMenu.getId(), "bi_report_create", "新增报表", "bi:report:create", 1));
        superAdminMenus.add(ensureButton(reportMenu.getId(), "bi_report_update", "编辑报表", "bi:report:update", 2));
        superAdminMenus.add(ensureButton(reportMenu.getId(), "bi_report_delete", "删除报表", "bi:report:delete", 3));
        superAdminMenus.add(ensureButton(reportMenu.getId(), "bi_report_publish", "发布报表", "bi:report:publish", 4));

        SysMenu dashMenu = ensureMenu(
                designDir.getId(), "bi_dashboards", "看板管理", "MENU",
                "/bi-design/dashboards", "core/bi/BiDashboardManageView", "DataBoard", "bi:dashboard:list", 30, true
        );
        superAdminMenus.add(dashMenu);
        superAdminMenus.add(ensureButton(dashMenu.getId(), "bi_dashboard_create", "新增看板", "bi:dashboard:create", 1));
        superAdminMenus.add(ensureButton(dashMenu.getId(), "bi_dashboard_update", "编辑看板", "bi:dashboard:update", 2));
        superAdminMenus.add(ensureButton(dashMenu.getId(), "bi_dashboard_delete", "删除看板", "bi:dashboard:delete", 3));
        superAdminMenus.add(ensureButton(dashMenu.getId(), "bi_dashboard_publish", "发布看板", "bi:dashboard:publish", 4));

        // 3. 幂等初始化开箱演示数据集、报表与看板
        seedDemoDataset();
        BiReportEntity demoReport = seedDemoReport();
        BiReportEntity demoPivotReport = seedDemoPivotReport();
        BiDashboardEntity demoDashboard = seedDemoDashboard();

        // 4. 同步已发布看板与报表菜单到「数据分析」目录下
        for (BiDashboardEntity dash : dashboardRepository.findAllByStatusOrderByMenuOrderAscIdAsc("PUBLISHED")) {
            if (!Boolean.TRUE.equals(dash.getMountMenu())) {
                continue;
            }
            String menuCode = "bi_dash_" + dash.getCode();
            boolean isNewDashMenu = menuRepository.findByCode(menuCode).isEmpty();
            SysMenu dashViewMenu = ensureMenu(
                    biDir.getId(),
                    menuCode,
                    dash.getTitle(),
                    "MENU",
                    "/bi/view/" + dash.getCode(),
                    "core/bi/BiDashboardPage",
                    dash.getMenuIcon() != null ? dash.getMenuIcon() : "DataAnalysis",
                    dash.getPermission(),
                    dash.getMenuOrder() != null ? dash.getMenuOrder() : 10,
                    true
            );
            superAdminMenus.add(dashViewMenu);
            if (isNewDashMenu && demoDashboard != null && dash.getCode().equals(demoDashboard.getCode())) {
                businessUserMenus.add(dashViewMenu);
            }
        }

        for (BiReportEntity rpt : reportRepository.findAllByStatusOrderByMenuOrderAscIdAsc("PUBLISHED")) {
            if (!Boolean.TRUE.equals(rpt.getMountMenu())) {
                continue;
            }
            String menuCode = "bi_rpt_" + rpt.getCode();
            boolean isNewRptMenu = menuRepository.findByCode(menuCode).isEmpty();
            SysMenu rptViewMenu = ensureMenu(
                    biDir.getId(),
                    menuCode,
                    rpt.getTitle(),
                    "MENU",
                    "/bi/report/" + rpt.getCode(),
                    "core/bi/BiReportPage",
                    rpt.getMenuIcon() != null ? rpt.getMenuIcon() : "Document",
                    rpt.getPermission(),
                    rpt.getMenuOrder() != null ? rpt.getMenuOrder() : 20,
                    true
            );
            superAdminMenus.add(rptViewMenu);
            boolean isDemoReport = (demoReport != null && rpt.getCode().equals(demoReport.getCode()))
                    || (demoPivotReport != null && rpt.getCode().equals(demoPivotReport.getCode()));
            if (isNewRptMenu && isDemoReport) {
                businessUserMenus.add(rptViewMenu);
            }
        }

        // 5. 为 SUPER_ADMIN 授权全部 BI 菜单；仅在首次创建演示菜单时为业务角色授予「数据分析」访问权
        roleRepository.findByCode("SUPER_ADMIN")
                .flatMap(r -> roleRepository.findWithMenusById(r.getId()))
                .ifPresent(role -> {
                    role.getMenus().addAll(superAdminMenus);
                    roleRepository.save(role);
                });

        if (!businessUserMenus.isEmpty()) {
            for (String roleCode : List.of("DEPT_MANAGER", "SALES_USER", "BI_ANALYST")) {
                roleRepository.findByCode(roleCode)
                        .flatMap(r -> roleRepository.findWithMenusById(r.getId()))
                        .ifPresent(role -> {
                            role.getMenus().addAll(businessUserMenus);
                            roleRepository.save(role);
                        });
            }
        }
    }

    /**
     * 清理旧版静态校验台菜单，避免与新版「BI 设计中心」菜单冲突。
     */
    private void cleanupLegacyStudioMenu() {
        menuRepository.findByCode("bi_studio").ifPresent(legacy -> {
            menuRepository.deleteRoleMenuBindings(legacy.getId());
            menuRepository.delete(legacy);
            log.info("已清理旧版静态 BI 校验台菜单 [bi_studio]");
        });
    }

    private void seedDemoDataset() {
        if (datasetRepository.existsByCode("sales_summary")) {
            return;
        }
        DatasetSpec.DimensionDef regionDim = new DatasetSpec.DimensionDef();
        regionDim.setField("region");
        regionDim.setColumn("region");
        regionDim.setLabel("销售大区");
        regionDim.setDictType("biz_region");

        DatasetSpec.DimensionDef statusDim = new DatasetSpec.DimensionDef();
        statusDim.setField("status");
        statusDim.setColumn("status");
        statusDim.setLabel("订单状态");
        statusDim.setDictType("biz_order_status");

        DatasetSpec.DimensionDef monthDim = new DatasetSpec.DimensionDef();
        monthDim.setField("order_month");
        monthDim.setColumn("order_date");
        monthDim.setDateGranularity("MONTH");
        monthDim.setLabel("下单月份");
        monthDim.setPrimaryDate(true);

        DatasetSpec.MetricDef totalAmount = new DatasetSpec.MetricDef();
        totalAmount.setField("total_amount");
        totalAmount.setKind("BASE");
        totalAmount.setAgg("SUM");
        totalAmount.setColumn("amount");
        totalAmount.setLabel("销售额");
        totalAmount.setFormat("currency_cny");

        DatasetSpec.MetricDef orderCount = new DatasetSpec.MetricDef();
        orderCount.setField("order_count");
        orderCount.setKind("BASE");
        orderCount.setAgg("COUNT");
        orderCount.setColumn("id");
        orderCount.setLabel("订单数");
        orderCount.setFormat("integer");

        DatasetSpec.MetricDef avgAmount = new DatasetSpec.MetricDef();
        avgAmount.setField("avg_amount");
        avgAmount.setKind("BASE");
        avgAmount.setAgg("AVG");
        avgAmount.setColumn("amount");
        avgAmount.setLabel("平均客单价");
        avgAmount.setFormat("currency_cny");

        DatasetSpec.MetricCondition completedCond = new DatasetSpec.MetricCondition();
        completedCond.setColumn("status");
        completedCond.setOperator("EQ");
        completedCond.setValue("COMPLETED");

        DatasetSpec.MetricDef completedAmount = new DatasetSpec.MetricDef();
        completedAmount.setField("completed_amount");
        completedAmount.setKind("BASE");
        completedAmount.setAgg("SUM");
        completedAmount.setColumn("amount");
        completedAmount.setConditions(List.of(completedCond));
        completedAmount.setLabel("已成交金额");
        completedAmount.setFormat("currency_cny");

        DatasetSpec.MetricDef distinctCustomers = new DatasetSpec.MetricDef();
        distinctCustomers.setField("distinct_customers");
        distinctCustomers.setKind("BASE");
        distinctCustomers.setAgg("COUNT_DISTINCT");
        distinctCustomers.setColumn("customer_name");
        distinctCustomers.setLabel("成交客户数");
        distinctCustomers.setFormat("integer");

        DatasetSpec.MetricDef completedRate = new DatasetSpec.MetricDef();
        completedRate.setField("completed_rate");
        completedRate.setKind("DERIVED");
        completedRate.setExpression("${completed_amount} / ${total_amount}");
        completedRate.setLabel("订单成交金额占比");
        completedRate.setFormat("percent");

        DatasetSpec.FilterDef dateFilter = new DatasetSpec.FilterDef();
        dateFilter.setField("order_date");
        dateFilter.setColumn("order_date");
        dateFilter.setLabel("下单日期");
        dateFilter.setType("date_range");

        DatasetSpec.FilterDef regionFilter = new DatasetSpec.FilterDef();
        regionFilter.setField("region");
        regionFilter.setColumn("region");
        regionFilter.setLabel("销售大区");
        regionFilter.setType("select");
        regionFilter.setDictType("biz_region");

        DatasetSpec.FilterDef statusFilter = new DatasetSpec.FilterDef();
        statusFilter.setField("status");
        statusFilter.setColumn("status");
        statusFilter.setLabel("订单状态");
        statusFilter.setType("select");
        statusFilter.setDictType("biz_order_status");

        BiDatasetService.DatasetSaveReq req = new BiDatasetService.DatasetSaveReq(
                "sales_summary",
                "销售经营汇总数据集",
                "基于示例销售订单表构建的标准低代码数据集（含条件聚合与衍生成交率指标，自动受行级数据权限隔离）",
                "table",
                "biz_sample_order",
                null,
                "bi:sales:view",
                "order_date",
                true,
                "dept_id",
                "owner_id",
                "ACTIVE",
                List.of(),
                List.of(regionDim, statusDim, monthDim),
                List.of(totalAmount, orderCount, avgAmount, completedAmount, distinctCustomers, completedRate),
                List.of(dateFilter, regionFilter, statusFilter)
        );
        datasetService.create(req);
        log.info("已初始化开箱演示数据集 [sales_summary]");
    }

    private BiReportEntity seedDemoReport() {
        if (reportRepository.existsByCode("sales_detail_report")) {
            return reportRepository.findByCode("sales_detail_report").orElse(null);
        }
        ReportSpec reportSpec = new ReportSpec();
        reportSpec.setCode("sales_detail_report");
        reportSpec.setTitle("大区销售汇总报表");
        reportSpec.setDescription("按大区与订单状态统计交易规模与成交质量的标准分组汇总报表（含多级表头与条件高亮）");
        reportSpec.setReportType("SUMMARY");
        reportSpec.setDatasetCode("sales_summary");
        reportSpec.setSummaryEnabled(true);
        reportSpec.setPageSize(10);

        List<ReportSpec.ReportColumnDef> cols = new ArrayList<>();
        ReportSpec.ReportColumnDef regionCol = col("region", "销售大区", null, "center", "text", "biz_region");
        regionCol.setSortable(true);
        ReportSpec.ReportColumnDef statusCol = col("status", "订单状态", null, "center", "text", "biz_order_status");
        statusCol.setSortable(true);
        ReportSpec.ReportColumnDef countCol = col("order_count", "订单数", "交易规模", "right", "integer", null);
        countCol.setSortable(true);
        ReportSpec.ReportColumnDef amountCol = col("total_amount", "销售额", "交易规模", "right", "currency_cny", null);
        amountCol.setSortable(true);
        ReportSpec.HighlightRule highRule = new ReportSpec.HighlightRule();
        highRule.setOperator("GTE");
        highRule.setThreshold("100000");
        highRule.setTextColor("#15803d");
        highRule.setBgColor("#f0fdf4");
        amountCol.setHighlightRules(List.of(highRule));

        ReportSpec.ReportColumnDef completedCol = col("completed_amount", "已成交金额", "成交质量", "right", "currency_cny", null);
        ReportSpec.ReportColumnDef rateCol = col("completed_rate", "成交金额占比", "成交质量", "right", "percent", null);

        cols.add(regionCol);
        cols.add(statusCol);
        cols.add(countCol);
        cols.add(amountCol);
        cols.add(completedCol);
        cols.add(rateCol);
        reportSpec.setColumns(cols);
        reportSpec.setFilters(demoReportFilters());

        String configJson = writeJson(reportSpec);
        LocalDateTime now = LocalDateTime.now();
        BiReportEntity entity = new BiReportEntity();
        entity.setCode("sales_detail_report");
        entity.setTitle("大区销售汇总报表");
        entity.setDescription(reportSpec.getDescription());
        entity.setDatasetCode("sales_summary");
        entity.setReportType("SUMMARY");
        entity.setPermission("bi:sales:view");
        entity.setStatus("PUBLISHED");
        entity.setCurrentVersion(1);
        entity.setMountMenu(true);
        entity.setMenuIcon("Document");
        entity.setMenuOrder(20);
        entity.setDraftConfigJson(configJson);
        entity.setPublishedConfigJson(configJson);
        entity.setPublishedAt(now);
        entity.setPublishedBy(1L);
        entity = reportRepository.save(entity);

        savePublishVersion("REPORT", entity.getId(), entity.getCode(), 1, entity.getTitle(), configJson, "系统开箱初始化演示版本", now);
        log.info("已初始化开箱演示报表 [sales_detail_report]");
        return entity;
    }

    private BiReportEntity seedDemoPivotReport() {
        if (reportRepository.existsByCode("sales_region_month_pivot")) {
            return reportRepository.findByCode("sales_region_month_pivot").orElse(null);
        }
        ReportSpec pivotSpec = new ReportSpec();
        pivotSpec.setCode("sales_region_month_pivot");
        pivotSpec.setTitle("大区月度销售透视表");
        pivotSpec.setDescription("按销售大区（行）与下单月份（列）交叉透视销售额与订单数");
        pivotSpec.setReportType("PIVOT");
        pivotSpec.setDatasetCode("sales_summary");
        pivotSpec.setSummaryEnabled(true);
        pivotSpec.setPageSize(10);

        ReportSpec.PivotConfig pivot = new ReportSpec.PivotConfig();
        pivot.setRowDimensions(List.of("region"));
        pivot.setColumnDimension("order_month");
        pivot.setMetrics(List.of("total_amount", "order_count"));
        pivot.setShowRowTotal(true);
        pivot.setShowColTotal(true);
        pivot.setMaxColumnBuckets(24);
        pivotSpec.setPivotConfig(pivot);
        pivotSpec.setFilters(demoReportFilters());

        String configJson = writeJson(pivotSpec);
        LocalDateTime now = LocalDateTime.now();
        BiReportEntity entity = new BiReportEntity();
        entity.setCode("sales_region_month_pivot");
        entity.setTitle("大区月度销售透视表");
        entity.setDescription(pivotSpec.getDescription());
        entity.setDatasetCode("sales_summary");
        entity.setReportType("PIVOT");
        entity.setPermission("bi:sales:view");
        entity.setStatus("PUBLISHED");
        entity.setCurrentVersion(1);
        entity.setMountMenu(true);
        entity.setMenuIcon("Grid");
        entity.setMenuOrder(25);
        entity.setDraftConfigJson(configJson);
        entity.setPublishedConfigJson(configJson);
        entity.setPublishedAt(now);
        entity.setPublishedBy(1L);
        entity = reportRepository.save(entity);

        savePublishVersion("REPORT", entity.getId(), entity.getCode(), 1, entity.getTitle(), configJson, "系统开箱初始化演示透视表", now);
        log.info("已初始化开箱演示透视报表 [sales_region_month_pivot]");
        return entity;
    }

    private List<DashboardSpec.GlobalFilterDef> demoReportFilters() {
        DashboardSpec.GlobalFilterDef fDate = new DashboardSpec.GlobalFilterDef();
        fDate.setField("order_date");
        fDate.setLabel("下单日期");
        fDate.setType("date_range");

        DashboardSpec.GlobalFilterDef fRegion = new DashboardSpec.GlobalFilterDef();
        fRegion.setField("region");
        fRegion.setLabel("销售大区");
        fRegion.setType("select");
        fRegion.setDictType("biz_region");

        DashboardSpec.GlobalFilterDef fStatus = new DashboardSpec.GlobalFilterDef();
        fStatus.setField("status");
        fStatus.setLabel("订单状态");
        fStatus.setType("select");
        fStatus.setDictType("biz_order_status");
        return List.of(fDate, fRegion, fStatus);
    }

    private BiDashboardEntity seedDemoDashboard() {
        if (dashboardRepository.existsByCode("sales_overview")) {
            return dashboardRepository.findByCode("sales_overview").orElse(null);
        }
        DashboardSpec spec = new DashboardSpec();
        spec.setCode("sales_overview");
        spec.setTitle("销售经营分析看板");
        spec.setDescription("面向业务管理者与销售人员的开箱示例经营分析看板");
        spec.setPermission("bi:sales:view");
        spec.setTheme("LIGHT");

        DashboardSpec.GlobalFilterDef fDate = new DashboardSpec.GlobalFilterDef();
        fDate.setField("order_date");
        fDate.setLabel("下单日期");
        fDate.setType("date_range");

        DashboardSpec.GlobalFilterDef fRegion = new DashboardSpec.GlobalFilterDef();
        fRegion.setField("region");
        fRegion.setLabel("销售大区");
        fRegion.setType("select");
        fRegion.setDictType("biz_region");

        DashboardSpec.GlobalFilterDef fStatus = new DashboardSpec.GlobalFilterDef();
        fStatus.setField("status");
        fStatus.setLabel("订单状态");
        fStatus.setType("select");
        fStatus.setDictType("biz_order_status");

        spec.setGlobalFilters(List.of(fDate, fRegion, fStatus));

        DashboardSpec.WidgetSpec w1 = widget("kpi_revenue", "kpi", "总销售额", 3, "sales_summary");
        w1.setMetric("total_amount");
        w1.setSubMetric("completed_amount");

        DashboardSpec.WidgetSpec w2 = widget("kpi_orders", "kpi", "订单总数", 3, "sales_summary");
        w2.setMetric("order_count");

        DashboardSpec.WidgetSpec w3 = widget("kpi_avg_order", "kpi", "平均客单价", 3, "sales_summary");
        w3.setMetric("avg_amount");

        DashboardSpec.WidgetSpec wGauge = widget("gauge_completed_rate", "gauge", "成交金额占比", 3, "sales_summary");
        wGauge.setMetric("completed_rate");
        wGauge.setTargetValue(java.math.BigDecimal.ONE);
        wGauge.getGrid().setHeight(150);

        DashboardSpec.WidgetSpec w4 = widget("chart_region_bar", "bar", "各大区销售额对比", 7, "sales_summary");
        w4.setXAxis("region");
        w4.setSeries(List.of("total_amount"));
        w4.setCrossFilterEnabled(true);
        DashboardSpec.DrillDownConfig drill = new DashboardSpec.DrillDownConfig();
        drill.setEnabled(true);
        drill.setReportCode("sales_detail_report");
        drill.setTargetField("region");
        w4.setDrillDown(drill);

        DashboardSpec.WidgetSpec w5 = widget("chart_status_pie", "pie", "订单状态分布", 5, "sales_summary");
        w5.setDimension("status");
        w5.setMetric("order_count");
        w5.setCrossFilterEnabled(true);
        w5.getChartStyle().setDonut(true);

        DashboardSpec.WidgetSpec w6 = widget("chart_monthly_trend", "line", "月度销售趋势", 12, "sales_summary");
        w6.setXAxis("order_month");
        w6.setSeries(List.of("total_amount", "order_count"));
        w6.getChartStyle().setArea(true);
        w6.getChartStyle().setSmooth(true);

        DashboardSpec.WidgetSpec w7 = widget("table_detail", "table", "大区与状态汇总明细报表", 12, "sales_summary");
        w7.setColumns(List.of("region", "status", "order_count", "total_amount", "avg_amount", "completed_rate"));
        w7.setExportable(true);

        DashboardSpec.WidgetSpec embeddedPivot = new DashboardSpec.WidgetSpec();
        embeddedPivot.setId("embed_pivot_report");
        embeddedPivot.setType("report");
        embeddedPivot.setTitle("大区月度销售透视表");
        embeddedPivot.getGrid().setColSpan(12);
        embeddedPivot.setReportCode("sales_region_month_pivot");

        DashboardSpec.TabPaneSpec tab1 = new DashboardSpec.TabPaneSpec();
        tab1.setId("tab_summary");
        tab1.setLabel("汇总明细");
        tab1.setWidgets(List.of(w7));

        DashboardSpec.TabPaneSpec tab2 = new DashboardSpec.TabPaneSpec();
        tab2.setId("tab_pivot");
        tab2.setLabel("交叉透视报表");
        tab2.setWidgets(List.of(embeddedPivot));

        DashboardSpec.WidgetSpec wTabs = new DashboardSpec.WidgetSpec();
        wTabs.setId("tabs_detail_analysis");
        wTabs.setType("tabs");
        wTabs.setTitle("多维明细与透视分析");
        wTabs.getGrid().setColSpan(12);
        wTabs.setTabs(List.of(tab1, tab2));

        spec.setWidgets(List.of(w1, w2, w3, wGauge, w4, w5, w6, wTabs));

        String configJson = writeJson(spec);
        LocalDateTime now = LocalDateTime.now();
        BiDashboardEntity entity = new BiDashboardEntity();
        entity.setCode("sales_overview");
        entity.setTitle("销售经营分析看板");
        entity.setDescription(spec.getDescription());
        entity.setPermission("bi:sales:view");
        entity.setTheme("LIGHT");
        entity.setStatus("PUBLISHED");
        entity.setCurrentVersion(1);
        entity.setMountMenu(true);
        entity.setMenuIcon("DataAnalysis");
        entity.setMenuOrder(10);
        entity.setDraftConfigJson(configJson);
        entity.setPublishedConfigJson(configJson);
        entity.setPublishedAt(now);
        entity.setPublishedBy(1L);
        entity = dashboardRepository.save(entity);

        savePublishVersion("DASHBOARD", entity.getId(), entity.getCode(), 1, entity.getTitle(), configJson, "系统开箱初始化演示版本", now);
        log.info("已初始化开箱演示看板 [sales_overview]");
        return entity;
    }

    private void savePublishVersion(
            String resourceType,
            Long resourceId,
            String resourceCode,
            int versionNo,
            String title,
            String configJson,
            String remark,
            LocalDateTime publishedAt
    ) {
        BiPublishVersionEntity ver = new BiPublishVersionEntity();
        ver.setResourceType(resourceType);
        ver.setResourceId(resourceId);
        ver.setResourceCode(resourceCode);
        ver.setVersionNo(versionNo);
        ver.setTitle(title);
        ver.setConfigJson(configJson);
        ver.setRemark(remark);
        ver.setPublishedBy(1L);
        ver.setPublishedByName("系统管理员");
        ver.setPublishedAt(publishedAt);
        versionRepository.save(ver);
    }

    private ReportSpec.ReportColumnDef col(
            String field,
            String label,
            String groupTitle,
            String align,
            String format,
            String dictType
    ) {
        ReportSpec.ReportColumnDef c = new ReportSpec.ReportColumnDef();
        c.setField(field);
        c.setLabel(label);
        c.setGroupTitle(groupTitle);
        c.setAlign(align);
        c.setFormat(format);
        c.setDictType(dictType);
        return c;
    }

    private DashboardSpec.WidgetSpec widget(String id, String type, String title, int colSpan, String dataset) {
        DashboardSpec.WidgetSpec w = new DashboardSpec.WidgetSpec();
        w.setId(id);
        w.setType(type);
        w.setTitle(title);
        DashboardSpec.GridConfig grid = new DashboardSpec.GridConfig();
        grid.setColSpan(colSpan);
        w.setGrid(grid);
        w.setDataset(dataset);
        return w;
    }

    private SysMenu ensureMenu(
            Long parentId,
            String code,
            String title,
            String type,
            String routePath,
            String component,
            String icon,
            String permCode,
            int orderNo,
            boolean visible
    ) {
        SysMenu menu = menuRepository.findByCode(code).orElseGet(SysMenu::new);
        menu.setParentId(parentId);
        menu.setCode(code);
        menu.setTitle(title);
        menu.setType(type);
        menu.setRoutePath(routePath);
        menu.setComponent(component);
        menu.setIcon(icon);
        menu.setPermCode(permCode);
        menu.setOrderNo(orderNo);
        menu.setVisible(visible);
        return menuRepository.save(menu);
    }

    private SysMenu ensureButton(Long parentId, String code, String title, String permCode, int orderNo) {
        return ensureMenu(parentId, code, title, "BUTTON", null, null, null, permCode, orderNo, false);
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("序列化默认 BI 配置失败", e);
        }
    }
}
