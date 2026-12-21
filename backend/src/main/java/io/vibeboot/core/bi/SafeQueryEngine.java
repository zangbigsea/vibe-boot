package io.vibeboot.core.bi;

import io.vibeboot.core.auth.CurrentUser;
import io.vibeboot.core.auth.CurrentUserService;
import io.vibeboot.core.auth.DataScopeType;
import io.vibeboot.core.bi.model.DashboardSpec;
import io.vibeboot.core.bi.model.DatasetSpec;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.system.entity.SysDictData;
import io.vibeboot.core.system.repository.SysDictDataRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSetMetaData;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 低代码 BI 安全查询引擎：
 * 1. 所有物理表名、列名均通过 {@link BiSqlGuard} 白名单与标识符正则校验，杜绝 SQL 注入；
 * 2. {@code safe_sql} 模式经 JSqlParser 解析 AST，强制仅允许单条只读 SELECT 且禁止访问系统敏感表，支持命名参数预编译绑定；
 * 3. 自动结合 {@link CurrentUserService} 注入行级数据权限（ALL / DEPT_AND_CHILD / DEPT / SELF）与筛选参数；
 * 4. 支持跨库日期粒度截断、条件聚合指标、四则衍生计算指标（防除零）与基于主日期字段的同环比自动推算。
 */
@Service
@RequiredArgsConstructor
public class SafeQueryEngine {

    private static final Set<String> ALLOWED_AGGS = Set.of("SUM", "COUNT", "COUNT_DISTINCT", "AVG", "MIN", "MAX");
    private static final int PREVIEW_ROW_LIMIT = 20;
    private static final int TABLE_ROW_LIMIT = 2000;

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final CurrentUserService currentUserService;
    private final BiDatasetService datasetService;
    private final BiMetadataService metadataService;
    private final SysDictDataRepository dictDataRepository;

    /**
     * 为当前登录用户执行指定看板组件的数据查询。
     *
     * @param dashboard 看板定义
     * @param widget    组件定义
     * @param filters   前端提交的筛选条件映射
     * @return 组件渲染结果（根据组件类型返回 KpiResult / ChartResult / PieResult / TableResult）
     */
    public Object executeWidget(
            DashboardSpec dashboard,
            DashboardSpec.WidgetSpec widget,
            Map<String, Object> filters
    ) {
        CurrentUser user = currentUserService.getCurrentUser();
        return executeWidgetForUser(dashboard, widget, filters, user);
    }

    /**
     * 为指定用户上下文执行组件查询（便于自动化护栏测试使用虚拟管理员上下文试跑校验）。
     *
     * @param dashboard 看板定义
     * @param widget    组件定义
     * @param filters   筛选条件映射
     * @param user      用户上下文
     * @return 组件渲染结果
     */
    public Object executeWidgetForUser(
            DashboardSpec dashboard,
            DashboardSpec.WidgetSpec widget,
            Map<String, Object> filters,
            CurrentUser user
    ) {
        DatasetSpec dataset = datasetService.getSpecByCode(widget.getDataset());
        return executeWidgetForDataset(dataset, widget, filters, user);
    }

    /**
     * 基于给定的 {@link DatasetSpec} 执行单个组件查询（可用于试跑与护栏测试）。
     *
     * @param dataset 数据集定义
     * @param widget  组件定义
     * @param filters 筛选条件映射
     * @param user    用户上下文
     * @return 组件渲染结果
     */
    public Object executeWidgetForDataset(
            DatasetSpec dataset,
            DashboardSpec.WidgetSpec widget,
            Map<String, Object> filters,
            CurrentUser user
    ) {
        return switch (widget.getType()) {
            case "kpi", "gauge" -> queryKpi(dataset, widget, filters, user);
            case "bar", "line" -> queryBarOrLine(dataset, widget, filters, user);
            case "pie", "funnel" -> queryPie(dataset, widget, filters, user);
            case "table" -> queryTable(dataset, widget, filters, user, TABLE_ROW_LIMIT);
            default -> throw new BizException(ErrorCode.BAD_REQUEST, "不支持的 BI 组件类型: " + widget.getType());
        };
    }

    /**
     * 在线试跑数据集配置（支持尚未保存的草稿配置），返回原始明细或聚合结果（最多 20 行）。
     *
     * @param dataset     数据集定义
     * @param mode        试跑模式（RAW 原始明细 / AGGREGATED 聚合分析）
     * @param filters     筛选参数（含 SQL 动态参数）
     * @param compareType 同环比模式（NONE / YOY / MOM / PREV_PERIOD）
     * @param user        当前用户上下文
     * @return 试跑结果
     */
    public DatasetPreviewResult previewDataset(
            DatasetSpec dataset,
            String mode,
            Map<String, Object> filters,
            String compareType,
            CurrentUser user
    ) {
        if ("RAW".equalsIgnoreCase(mode)) {
            return previewRawRows(dataset, filters, user);
        }
        List<KpiResult> kpis = new ArrayList<>();
        for (DatasetSpec.MetricDef m : dataset.getMetrics()) {
            DashboardSpec.WidgetSpec kpiWidget = new DashboardSpec.WidgetSpec();
            kpiWidget.setId("preview_kpi_" + m.getField());
            kpiWidget.setType("kpi");
            kpiWidget.setTitle(m.getLabel());
            kpiWidget.setMetric(m.getField());
            kpiWidget.setCompareType(compareType != null ? compareType : "NONE");
            kpis.add(queryKpi(dataset, kpiWidget, filters, user));
        }

        List<String> cols = new ArrayList<>();
        dataset.getDimensions().forEach(d -> cols.add(d.getField()));
        dataset.getMetrics().forEach(m -> cols.add(m.getField()));
        if (cols.isEmpty()) {
            return new DatasetPreviewResult("AGGREGATED", List.of(), List.of(), kpis);
        }

        DashboardSpec.WidgetSpec tableWidget = new DashboardSpec.WidgetSpec();
        tableWidget.setId("preview_table");
        tableWidget.setType("table");
        tableWidget.setTitle("聚合预览");
        tableWidget.setColumns(cols);
        TableResult table = queryTable(dataset, tableWidget, filters, user, PREVIEW_ROW_LIMIT);
        return new DatasetPreviewResult("AGGREGATED", table.columns(), table.rows(), kpis);
    }

    /**
     * 执行原始明细前 20 条预览查询。
     */
    private DatasetPreviewResult previewRawRows(
            DatasetSpec dataset,
            Map<String, Object> filters,
            CurrentUser user
    ) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String fromAndWhere = buildFromAndWhere(dataset, filters, user, params);
        String sql = "SELECT * " + fromAndWhere + " LIMIT " + PREVIEW_ROW_LIMIT;

        List<ColumnMeta> columnMetas = new ArrayList<>();
        List<Map<String, Object>> rows = jdbcTemplate.query(sql, params, rs -> {
            ResultSetMetaData md = rs.getMetaData();
            int count = md.getColumnCount();
            List<String> colNames = new ArrayList<>(count);
            for (int i = 1; i <= count; i++) {
                String label = md.getColumnLabel(i);
                String name = (label != null && !label.isBlank() ? label : md.getColumnName(i)).toLowerCase();
                colNames.add(name);
                columnMetas.add(new ColumnMeta(name, name, "dimension", "text"));
            }
            List<Map<String, Object>> list = new ArrayList<>();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= count; i++) {
                    row.put(colNames.get(i - 1), rs.getObject(i));
                }
                list.add(row);
            }
            return list;
        });

        return new DatasetPreviewResult("RAW", columnMetas, rows != null ? rows : List.of(), List.of());
    }

    /**
     * 执行单值 KPI 指标聚合查询（支持衍生指标与自动同环比对比）。
     */
    private KpiResult queryKpi(
            DatasetSpec dataset,
            DashboardSpec.WidgetSpec widget,
            Map<String, Object> filters,
            CurrentUser user
    ) {
        DatasetSpec.MetricDef metric = findMetric(dataset, widget.getMetric());
        String compareType = widget.getCompareType() != null ? widget.getCompareType().toUpperCase() : "NONE";

        String subLabel = null;
        Object subValue = null;
        String subFormat = null;
        if (widget.getSubMetric() != null && !widget.getSubMetric().isBlank()) {
            DatasetSpec.MetricDef subDef = findMetric(dataset, widget.getSubMetric());
            subLabel = subDef.getLabel();
            subFormat = subDef.getFormat();
            subValue = evaluateSingleMetric(dataset, subDef, filters, user);
        }

        if ("NONE".equals(compareType) || compareType.isBlank()) {
            BigDecimal currentVal = evaluateSingleMetric(dataset, metric, filters, user);
            return new KpiResult(metric.getLabel(), currentVal, metric.getFormat(), null, null, null, null, subLabel, subValue, subFormat);
        }

        DateWindowPair windowPair = resolveCompareWindows(dataset, filters, compareType);
        if (windowPair == null) {
            BigDecimal currentVal = evaluateSingleMetric(dataset, metric, filters, user);
            return new KpiResult(metric.getLabel(), currentVal, metric.getFormat(), compareType, null, null, null, subLabel, subValue, subFormat);
        }

        Map<String, Object> currentFilters = withDateWindow(filters, windowPair.filterField(), windowPair.currentStart(), windowPair.currentEnd());
        Map<String, Object> prevFilters = withDateWindow(filters, windowPair.filterField(), windowPair.prevStart(), windowPair.prevEnd());

        BigDecimal currentVal = evaluateSingleMetric(dataset, metric, currentFilters, user);
        BigDecimal prevVal = evaluateSingleMetric(dataset, metric, prevFilters, user);
        BigDecimal delta = currentVal.subtract(prevVal);
        BigDecimal growthRate = prevVal.compareTo(BigDecimal.ZERO) == 0
                ? null
                : delta.divide(prevVal.abs(), 4, RoundingMode.HALF_UP);

        return new KpiResult(
                metric.getLabel(),
                currentVal,
                metric.getFormat(),
                compareType,
                prevVal,
                delta,
                growthRate,
                subLabel,
                subValue,
                subFormat
        );
    }

    /**
     * 计算单个指标（基础指标或衍生指标）在指定筛选条件下的汇总值。
     */
    private BigDecimal evaluateSingleMetric(
            DatasetSpec dataset,
            DatasetSpec.MetricDef metric,
            Map<String, Object> filters,
            CurrentUser user
    ) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String fromAndWhere = buildFromAndWhere(dataset, filters, user, params);
        AtomicInteger mcCounter = new AtomicInteger(0);

        if (isDerivedMetric(metric)) {
            List<DatasetSpec.MetricDef> deps = resolveRequiredBaseMetrics(dataset, List.of(metric));
            if (deps.isEmpty()) {
                return DerivedMetricEvaluator.evaluate(metric.getExpression(), Map.of());
            }
            StringBuilder select = new StringBuilder("SELECT ");
            for (int i = 0; i < deps.size(); i++) {
                if (i > 0) {
                    select.append(", ");
                }
                select.append(buildMetricExpr(deps.get(i), params, mcCounter)).append(" AS _bm_").append(i);
            }
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(select + " " + fromAndWhere, params);
            Map<String, BigDecimal> baseValues = new HashMap<>();
            if (!rows.isEmpty()) {
                Map<String, Object> row = rows.get(0);
                for (int i = 0; i < deps.size(); i++) {
                    baseValues.put(deps.get(i).getField(), toBigDecimal(findCaseInsensitive(row, "_bm_" + i)));
                }
            }
            return DerivedMetricEvaluator.evaluate(metric.getExpression(), baseValues);
        }

        String sql = "SELECT " + buildMetricExpr(metric, params, mcCounter) + " AS val " + fromAndWhere;
        Object rawVal = jdbcTemplate.queryForObject(sql, params, Object.class);
        return toBigDecimal(rawVal);
    }

    /**
     * 执行柱状图或折线图分组聚合查询（支持多序列中混排衍生指标）。
     */
    private ChartResult queryBarOrLine(
            DatasetSpec dataset,
            DashboardSpec.WidgetSpec widget,
            Map<String, Object> filters,
            CurrentUser user
    ) {
        DatasetSpec.DimensionDef dim = findDimension(dataset, widget.getXAxis());
        String dimSql = resolveDimensionExpr(dim);

        List<DatasetSpec.MetricDef> requestedMetrics = widget.getSeries().stream()
                .map(s -> findMetric(dataset, s))
                .toList();
        if (requestedMetrics.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "图表组件缺少 series 指标配置: " + widget.getId());
        }

        List<DatasetSpec.MetricDef> baseMetrics = resolveRequiredBaseMetrics(dataset, requestedMetrics);
        MapSqlParameterSource params = new MapSqlParameterSource();
        String fromAndWhere = buildFromAndWhere(dataset, filters, user, params);
        AtomicInteger mcCounter = new AtomicInteger(0);

        StringBuilder select = new StringBuilder("SELECT ").append(dimSql).append(" AS category");
        for (int i = 0; i < baseMetrics.size(); i++) {
            select.append(", ").append(buildMetricExpr(baseMetrics.get(i), params, mcCounter)).append(" AS m").append(i);
        }
        String sql = select + " " + fromAndWhere + " GROUP BY " + dimSql + " ORDER BY category ASC";

        Map<String, String> dimDict = loadDictMap(dim.getDictType());
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, params);
        List<String> categories = new ArrayList<>();
        List<String> rawCategories = new ArrayList<>();
        List<List<Object>> seriesData = new ArrayList<>();
        for (int i = 0; i < requestedMetrics.size(); i++) {
            seriesData.add(new ArrayList<>());
        }

        for (Map<String, Object> row : rows) {
            String rawCat = String.valueOf(findCaseInsensitive(row, "category"));
            rawCategories.add(rawCat);
            categories.add(dimDict.getOrDefault(rawCat, rawCat));
            Map<String, BigDecimal> rowBaseValues = extractBaseMetricRowValues(baseMetrics, row, "m");
            for (int i = 0; i < requestedMetrics.size(); i++) {
                DatasetSpec.MetricDef m = requestedMetrics.get(i);
                seriesData.get(i).add(computeMetricValue(m, rowBaseValues));
            }
        }

        List<ChartSeries> series = new ArrayList<>();
        for (int i = 0; i < requestedMetrics.size(); i++) {
            DatasetSpec.MetricDef m = requestedMetrics.get(i);
            series.add(new ChartSeries(m.getField(), m.getLabel(), m.getFormat(), seriesData.get(i)));
        }
        return new ChartResult(categories, rawCategories, series);
    }

    /**
     * 执行饼图分组聚合查询（支持基础指标与衍生指标）。
     */
    private PieResult queryPie(
            DatasetSpec dataset,
            DashboardSpec.WidgetSpec widget,
            Map<String, Object> filters,
            CurrentUser user
    ) {
        DatasetSpec.DimensionDef dim = findDimension(dataset, widget.getDimension());
        DatasetSpec.MetricDef metric = findMetric(dataset, widget.getMetric());
        String dimSql = resolveDimensionExpr(dim);

        List<DatasetSpec.MetricDef> baseMetrics = resolveRequiredBaseMetrics(dataset, List.of(metric));
        MapSqlParameterSource params = new MapSqlParameterSource();
        String fromAndWhere = buildFromAndWhere(dataset, filters, user, params);
        AtomicInteger mcCounter = new AtomicInteger(0);

        StringBuilder select = new StringBuilder("SELECT ").append(dimSql).append(" AS name");
        for (int i = 0; i < baseMetrics.size(); i++) {
            select.append(", ").append(buildMetricExpr(baseMetrics.get(i), params, mcCounter)).append(" AS m").append(i);
        }
        String sql = select + " " + fromAndWhere + " GROUP BY " + dimSql;

        Map<String, String> dimDict = loadDictMap(dim.getDictType());
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, params);
        List<PieItem> items = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Map<String, BigDecimal> rowBaseValues = extractBaseMetricRowValues(baseMetrics, row, "m");
            BigDecimal val = computeMetricValue(metric, rowBaseValues);
            String rawName = String.valueOf(findCaseInsensitive(row, "name"));
            items.add(new PieItem(dimDict.getOrDefault(rawName, rawName), rawName, val));
        }
        items.sort((a, b) -> toBigDecimal(b.value()).compareTo(toBigDecimal(a.value())));
        return new PieResult(metric.getLabel(), metric.getFormat(), items);
    }

    /**
     * 执行明细/汇总表格查询（自动支持维度、基础指标与衍生指标混排分组，默认上限 2000 行）。
     */
    public TableResult queryTable(
            DatasetSpec dataset,
            DashboardSpec.WidgetSpec widget,
            Map<String, Object> filters,
            CurrentUser user,
            int maxRows
    ) {
        List<ColumnMeta> columnMetas = new ArrayList<>();
        List<DatasetSpec.DimensionDef> selectedDims = new ArrayList<>();
        List<DatasetSpec.MetricDef> selectedMetrics = new ArrayList<>();

        Map<String, Map<String, String>> dictLabels = new LinkedHashMap<>();
        for (String colField : widget.getColumns()) {
            Optional<DatasetSpec.DimensionDef> dimOpt = dataset.getDimensions().stream()
                    .filter(d -> d.getField().equals(colField))
                    .findFirst();
            if (dimOpt.isPresent()) {
                DatasetSpec.DimensionDef dim = dimOpt.get();
                selectedDims.add(dim);
                String dictType = dim.getDictType() != null && !dim.getDictType().isBlank()
                        ? dim.getDictType().trim() : null;
                if (dictType != null) {
                    dictLabels.computeIfAbsent(dictType, this::loadDictMap);
                }
                columnMetas.add(new ColumnMeta(dim.getField(), dim.getLabel(), "dimension", "text", dictType));
                continue;
            }
            DatasetSpec.MetricDef metric = findMetric(dataset, colField);
            selectedMetrics.add(metric);
            columnMetas.add(new ColumnMeta(metric.getField(), metric.getLabel(), "metric", metric.getFormat(), null));
        }

        if (columnMetas.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "表格组件缺少 columns 配置: " + widget.getId());
        }

        MapSqlParameterSource params = new MapSqlParameterSource();
        String fromAndWhere = buildFromAndWhere(dataset, filters, user, params);
        AtomicInteger mcCounter = new AtomicInteger(0);

        List<String> selectExprs = new ArrayList<>();
        List<String> groupByExprs = new ArrayList<>();
        for (DatasetSpec.DimensionDef dim : selectedDims) {
            String expr = resolveDimensionExpr(dim);
            String safeAlias = BiSqlGuard.requireIdentifier(dim.getField());
            selectExprs.add(expr + " AS " + safeAlias);
            groupByExprs.add(expr);
        }

        List<DatasetSpec.MetricDef> baseMetrics = resolveRequiredBaseMetrics(dataset, selectedMetrics);
        for (int i = 0; i < baseMetrics.size(); i++) {
            selectExprs.add(buildMetricExpr(baseMetrics.get(i), params, mcCounter) + " AS _bm_" + i);
        }

        StringBuilder sql = new StringBuilder("SELECT ")
                .append(String.join(", ", selectExprs))
                .append(" ")
                .append(fromAndWhere);

        if (!selectedMetrics.isEmpty() && !groupByExprs.isEmpty()) {
            sql.append(" GROUP BY ").append(String.join(", ", groupByExprs));
        }
        if (!groupByExprs.isEmpty()) {
            sql.append(" ORDER BY ").append(groupByExprs.get(0)).append(" ASC");
        }
        sql.append(" LIMIT ").append(Math.max(1, maxRows));

        List<Map<String, Object>> rawRows = jdbcTemplate.queryForList(sql.toString(), params);
        List<Map<String, Object>> normalizedRows = new ArrayList<>(rawRows.size());
        for (Map<String, Object> raw : rawRows) {
            Map<String, BigDecimal> rowBaseValues = extractBaseMetricRowValues(baseMetrics, raw, "_bm_");
            Map<String, Object> item = new LinkedHashMap<>();
            for (ColumnMeta meta : columnMetas) {
                if ("dimension".equals(meta.kind())) {
                    item.put(meta.field(), findCaseInsensitive(raw, meta.field()));
                } else {
                    DatasetSpec.MetricDef m = findMetric(dataset, meta.field());
                    item.put(meta.field(), computeMetricValue(m, rowBaseValues));
                }
            }
            normalizedRows.add(item);
        }
        return new TableResult(columnMetas, normalizedRows, dictLabels);
    }

    /**
     * 构造安全 FROM 子句、逻辑删除保护、数据权限过滤、SQL 动态参数绑定及全局筛选条件。
     */
    String buildFromAndWhere(
            DatasetSpec dataset,
            Map<String, Object> filters,
            CurrentUser user,
            MapSqlParameterSource params
    ) {
        StringBuilder sb = new StringBuilder();
        DatasetSpec.SourceConfig src = dataset.getSource();
        if (src == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "数据集缺少 source 数据源配置");
        }

        if ("table".equalsIgnoreCase(src.getType())) {
            String table = BiSqlGuard.requireSafeTable(src.getTable());
            sb.append("FROM ").append(table).append(" WHERE 1=1");
            if (metadataService.hasColumn(table, "deleted")) {
                sb.append(" AND deleted = false");
            }
        } else if ("safe_sql".equalsIgnoreCase(src.getType())) {
            String safeSql = BiSqlGuard.validateSafeSql(src.getSql());
            bindSqlParams(dataset, filters, params);
            sb.append("FROM (").append(safeSql).append(") _bi_src WHERE 1=1");
        } else {
            throw new BizException(ErrorCode.BAD_REQUEST, "不支持的数据源类型: " + src.getType());
        }

        // 注入行级数据权限（不可被前端或配置绕过）
        DatasetSpec.DataScopeConfig ds = dataset.getDataScope();
        if (ds != null && ds.isEnabled() && user.dataScope() != DataScopeType.ALL) {
            String deptCol = BiSqlGuard.requireIdentifier(ds.getDeptColumn());
            String userCol = BiSqlGuard.requireIdentifier(ds.getUserColumn());
            if (user.dataScope() == DataScopeType.SELF) {
                sb.append(" AND ").append(userCol).append(" = :_userId");
                params.addValue("_userId", user.userId());
            } else {
                Set<Long> deptIds = user.accessibleDeptIds();
                if (deptIds == null || deptIds.isEmpty()) {
                    sb.append(" AND ").append(userCol).append(" = :_userId");
                    params.addValue("_userId", user.userId());
                } else {
                    sb.append(" AND (").append(deptCol).append(" IN (:_deptIds) OR ")
                            .append(userCol).append(" = :_userId)");
                    params.addValue("_deptIds", deptIds);
                    params.addValue("_userId", user.userId());
                }
            }
        }

        // 应用数据集白名单内的筛选器条件
        if (dataset.getFilters() != null) {
            for (DatasetSpec.FilterDef f : dataset.getFilters()) {
                Object val = filters != null ? filters.get(f.getField()) : null;
                if (isBlankFilterValue(val) && f.getDefaultValue() != null && !f.getDefaultValue().isBlank()) {
                    val = f.getDefaultValue();
                }
                if (isBlankFilterValue(val)) {
                    continue;
                }
                String col = BiSqlGuard.requireIdentifier(
                        f.getColumn() != null && !f.getColumn().isBlank() ? f.getColumn() : f.getField()
                );
                String paramPrefix = "_f_" + f.getField();
                switch (f.getType()) {
                    case "text" -> {
                        sb.append(" AND LOWER(").append(col).append(") LIKE :").append(paramPrefix);
                        params.addValue(paramPrefix, "%" + String.valueOf(val).trim().toLowerCase() + "%");
                    }
                    case "select" -> {
                        sb.append(" AND ").append(col).append(" = :").append(paramPrefix);
                        params.addValue(paramPrefix, String.valueOf(val).trim());
                    }
                    case "date_range", "number_range" -> appendRangeFilter(sb, params, col, paramPrefix, val);
                    default -> {
                        // 忽略未知筛选类型
                    }
                }
            }
        }

        return sb.toString();
    }

    /**
     * 为 {@code safe_sql} 模式绑定命名参数（前端传值优先，缺省回退数据集定义的默认值）。
     */
    private void bindSqlParams(
            DatasetSpec dataset,
            Map<String, Object> filters,
            MapSqlParameterSource params
    ) {
        if (dataset.getSqlParams() == null) {
            return;
        }
        for (DatasetSpec.SqlParamDef p : dataset.getSqlParams()) {
            if (p.getName() == null || p.getName().isBlank()) {
                continue;
            }
            String name = BiSqlGuard.requireIdentifier(p.getName());
            Object raw = filters != null && filters.containsKey(name) && !isBlankFilterValue(filters.get(name))
                    ? filters.get(name)
                    : p.getDefaultValue();
            params.addValue(name, metadataService.coerceParamValue(p.getType(), raw));
        }
    }

    /**
     * 拼接区间筛选条件（支持数组 [start, end] 或 Map {start, end}）。
     */
    private void appendRangeFilter(
            StringBuilder sb,
            MapSqlParameterSource params,
            String col,
            String paramPrefix,
            Object rawVal
    ) {
        Object start = null;
        Object end = null;
        if (rawVal instanceof List<?> list) {
            if (!list.isEmpty()) {
                start = list.get(0);
            }
            if (list.size() > 1) {
                end = list.get(1);
            }
        } else if (rawVal instanceof Map<?, ?> map) {
            start = map.get("start");
            end = map.get("end");
        }
        if (!isBlankFilterValue(start)) {
            sb.append(" AND ").append(col).append(" >= :").append(paramPrefix).append("_start");
            params.addValue(paramPrefix + "_start", coerceDateOrRaw(start));
        }
        if (!isBlankFilterValue(end)) {
            sb.append(" AND ").append(col).append(" <= :").append(paramPrefix).append("_end");
            params.addValue(paramPrefix + "_end", coerceDateOrRaw(end));
        }
    }

    /**
     * 解析维度 SQL 表达式（支持跨库日期截断粒度、自定义安全表达式或物理列名）。
     */
    String resolveDimensionExpr(DatasetSpec.DimensionDef dim) {
        String col = BiSqlGuard.requireIdentifier(
                dim.getColumn() != null && !dim.getColumn().isBlank() ? dim.getColumn() : dim.getField()
        );
        String granularity = dim.getDateGranularity() != null ? dim.getDateGranularity().toUpperCase() : "NONE";
        if (!"NONE".equals(granularity) && !granularity.isBlank()) {
            return switch (granularity) {
                case "DAY" -> "SUBSTRING(CAST(" + col + " AS CHAR(32)), 1, 10)";
                case "MONTH" -> "SUBSTRING(CAST(" + col + " AS CHAR(32)), 1, 7)";
                case "YEAR" -> "SUBSTRING(CAST(" + col + " AS CHAR(32)), 1, 4)";
                case "WEEK" -> "CONCAT(CAST(EXTRACT(YEAR FROM " + col + ") AS CHAR(10)), '-W', "
                        + "CASE WHEN EXTRACT(WEEK FROM " + col + ") < 10 "
                        + "THEN CONCAT('0', CAST(EXTRACT(WEEK FROM " + col + ") AS CHAR(10))) "
                        + "ELSE CAST(EXTRACT(WEEK FROM " + col + ") AS CHAR(10)) END)";
                default -> throw new BizException(ErrorCode.BAD_REQUEST, "不支持的日期粒度: " + granularity);
            };
        }
        if (dim.getExpr() != null && !dim.getExpr().isBlank()) {
            String expr = dim.getExpr().trim();
            if (expr.contains(";") || expr.contains("--") || expr.contains("/*")) {
                throw new BizException(ErrorCode.BAD_REQUEST, "维度表达式包含非法字符: " + dim.getField());
            }
            return expr;
        }
        return col;
    }

    /**
     * 构造白名单校验后的基础指标聚合 SQL 表达式（支持 {@code COUNT_DISTINCT} 与条件聚合）。
     */
    String buildMetricExpr(
            DatasetSpec.MetricDef metric,
            MapSqlParameterSource params,
            AtomicInteger mcCounter
    ) {
        String agg = metric.getAgg() != null ? metric.getAgg().toUpperCase() : "";
        if (!ALLOWED_AGGS.contains(agg)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不支持的聚合函数: " + metric.getAgg());
        }
        String col = BiSqlGuard.requireIdentifier(metric.getColumn());
        String targetExpr = col;

        if (metric.getConditions() != null && !metric.getConditions().isEmpty()) {
            List<String> condClauses = new ArrayList<>();
            for (DatasetSpec.MetricCondition cond : metric.getConditions()) {
                if (cond.getColumn() == null || cond.getColumn().isBlank()) {
                    continue;
                }
                String condCol = BiSqlGuard.requireIdentifier(cond.getColumn());
                String op = cond.getOperator() != null ? cond.getOperator().toUpperCase() : "EQ";
                String pName = "_mc_" + mcCounter.getAndIncrement();
                if ("IN".equals(op)) {
                    List<String> values = Arrays.stream(String.valueOf(cond.getValue()).split(","))
                            .map(String::trim)
                            .filter(s -> !s.isEmpty())
                            .toList();
                    if (values.isEmpty()) {
                        continue;
                    }
                    condClauses.add(condCol + " IN (:" + pName + ")");
                    params.addValue(pName, values);
                } else {
                    String sqlOp = switch (op) {
                        case "EQ" -> "=";
                        case "NE" -> "<>";
                        case "GT" -> ">";
                        case "GTE" -> ">=";
                        case "LT" -> "<";
                        case "LTE" -> "<=";
                        default -> throw new BizException(ErrorCode.BAD_REQUEST, "不支持的条件操作符: " + op);
                    };
                    condClauses.add(condCol + " " + sqlOp + " :" + pName);
                    params.addValue(pName, coerceConditionValue(op, cond.getValue()));
                }
            }
            if (!condClauses.isEmpty()) {
                targetExpr = "CASE WHEN " + String.join(" AND ", condClauses) + " THEN " + col + " ELSE NULL END";
            }
        }

        if ("COUNT_DISTINCT".equals(agg)) {
            return "COUNT(DISTINCT " + targetExpr + ")";
        }
        return agg + "(" + targetExpr + ")";
    }

    /**
     * 展开查询所需的所有基础聚合指标（含衍生公式引用的依赖指标）。
     */
    List<DatasetSpec.MetricDef> resolveRequiredBaseMetrics(
            DatasetSpec dataset,
            List<DatasetSpec.MetricDef> requested
    ) {
        Map<String, DatasetSpec.MetricDef> ordered = new LinkedHashMap<>();
        for (DatasetSpec.MetricDef m : requested) {
            if (isDerivedMetric(m)) {
                Set<String> refs = DerivedMetricEvaluator.extractReferencedFields(m.getExpression());
                for (String ref : refs) {
                    DatasetSpec.MetricDef dep = findMetric(dataset, ref);
                    if (isDerivedMetric(dep)) {
                        throw new BizException(ErrorCode.BAD_REQUEST, "衍生指标不允许嵌套引用另一个衍生指标: " + ref);
                    }
                    ordered.putIfAbsent(dep.getField(), dep);
                }
            } else {
                ordered.putIfAbsent(m.getField(), m);
            }
        }
        return new ArrayList<>(ordered.values());
    }

    Map<String, BigDecimal> extractBaseMetricRowValues(
            List<DatasetSpec.MetricDef> baseMetrics,
            Map<String, Object> row,
            String aliasPrefix
    ) {
        Map<String, BigDecimal> values = new HashMap<>(baseMetrics.size() * 2);
        for (int i = 0; i < baseMetrics.size(); i++) {
            Object raw = findCaseInsensitive(row, aliasPrefix + i);
            values.put(baseMetrics.get(i).getField(), toBigDecimal(raw));
        }
        return values;
    }

    BigDecimal computeMetricValue(DatasetSpec.MetricDef metric, Map<String, BigDecimal> baseValues) {
        if (isDerivedMetric(metric)) {
            return DerivedMetricEvaluator.evaluate(metric.getExpression(), baseValues);
        }
        return baseValues.getOrDefault(metric.getField(), BigDecimal.ZERO);
    }

    boolean isDerivedMetric(DatasetSpec.MetricDef metric) {
        return "DERIVED".equalsIgnoreCase(metric.getKind());
    }

    /**
     * 解析同环比对比所需的当前窗口与上期/去年同期窗口。
     */
    DateWindowPair resolveCompareWindows(
            DatasetSpec dataset,
            Map<String, Object> filters,
            String compareType
    ) {
        String dateField = resolvePrimaryDateField(dataset);
        if (dateField == null) {
            return null;
        }
        String filterField = dataset.getFilters().stream()
                .filter(f -> dateField.equals(f.getField()) || dateField.equals(f.getColumn()))
                .map(DatasetSpec.FilterDef::getField)
                .findFirst()
                .orElse(null);
        if (filterField == null) {
            return null;
        }

        LocalDate curStart = null;
        LocalDate curEnd = null;
        Object rawDateVal = filters != null ? filters.get(filterField) : null;
        if (rawDateVal instanceof List<?> list && list.size() >= 2) {
            curStart = parseLocalDate(list.get(0));
            curEnd = parseLocalDate(list.get(1));
        } else if (rawDateVal instanceof Map<?, ?> map) {
            curStart = parseLocalDate(map.get("start"));
            curEnd = parseLocalDate(map.get("end"));
        }

        if (curStart == null || curEnd == null) {
            LocalDate now = LocalDate.now();
            curStart = now.withDayOfMonth(1);
            curEnd = now.withDayOfMonth(now.lengthOfMonth());
        }
        if (curEnd.isBefore(curStart)) {
            LocalDate tmp = curStart;
            curStart = curEnd;
            curEnd = tmp;
        }

        LocalDate prevStart;
        LocalDate prevEnd;
        switch (compareType) {
            case "YOY" -> {
                prevStart = curStart.minusYears(1);
                prevEnd = curEnd.minusYears(1);
            }
            case "MOM" -> {
                prevStart = curStart.minusMonths(1);
                prevEnd = curEnd.minusMonths(1);
            }
            case "PREV_PERIOD" -> {
                long days = ChronoUnit.DAYS.between(curStart, curEnd) + 1;
                prevEnd = curStart.minusDays(1);
                prevStart = prevEnd.minusDays(days - 1);
            }
            default -> {
                return null;
            }
        }
        return new DateWindowPair(filterField, curStart, curEnd, prevStart, prevEnd);
    }

    private String resolvePrimaryDateField(DatasetSpec dataset) {
        if (dataset.getPrimaryDateField() != null && !dataset.getPrimaryDateField().isBlank()) {
            return dataset.getPrimaryDateField().trim();
        }
        return dataset.getDimensions().stream()
                .filter(d -> Boolean.TRUE.equals(d.getPrimaryDate()))
                .map(DatasetSpec.DimensionDef::getField)
                .findFirst()
                .orElse(null);
    }

    Map<String, Object> withDateWindow(
            Map<String, Object> baseFilters,
            String filterField,
            LocalDate start,
            LocalDate end
    ) {
        Map<String, Object> copy = baseFilters != null ? new LinkedHashMap<>(baseFilters) : new LinkedHashMap<>();
        copy.put(filterField, List.of(start.toString(), end.toString()));
        return copy;
    }

    private LocalDate parseLocalDate(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof LocalDate ld) {
            return ld;
        }
        String s = String.valueOf(val).trim();
        if (s.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
            return LocalDate.parse(s);
        }
        return null;
    }

    DatasetSpec.DimensionDef findDimension(DatasetSpec dataset, String field) {
        return dataset.getDimensions().stream()
                .filter(d -> d.getField().equals(field))
                .findFirst()
                .orElseThrow(() -> new BizException(ErrorCode.BAD_REQUEST, "未找到维度定义: " + field));
    }

    DatasetSpec.MetricDef findMetric(DatasetSpec dataset, String field) {
        return dataset.getMetrics().stream()
                .filter(m -> m.getField().equals(field))
                .findFirst()
                .orElseThrow(() -> new BizException(ErrorCode.BAD_REQUEST, "未找到指标定义: " + field));
    }

    private boolean isBlankFilterValue(Object val) {
        if (val == null) {
            return true;
        }
        if (val instanceof String s) {
            return s.isBlank();
        }
        if (val instanceof Collection<?> c) {
            return c.isEmpty();
        }
        return false;
    }

    private Object coerceDateOrRaw(Object val) {
        if (val instanceof String s && s.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
            return LocalDate.parse(s);
        }
        return val;
    }

    private Object coerceConditionValue(String op, String rawVal) {
        if (rawVal == null) {
            return null;
        }
        String text = rawVal.trim();
        if (text.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
            return LocalDate.parse(text);
        }
        if (("GT".equals(op) || "GTE".equals(op) || "LT".equals(op) || "LTE".equals(op))
                && text.matches("^-?\\d+(\\.\\d+)?$")) {
            return new BigDecimal(text);
        }
        return text;
    }

    BigDecimal toBigDecimal(Object val) {
        if (val == null) {
            return BigDecimal.ZERO;
        }
        if (val instanceof BigDecimal bd) {
            return bd;
        }
        try {
            return new BigDecimal(String.valueOf(val));
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    Object findCaseInsensitive(Map<String, Object> map, String key) {
        if (map.containsKey(key)) {
            return map.get(key);
        }
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (e.getKey().equalsIgnoreCase(key)) {
                return e.getValue();
            }
        }
        return null;
    }

    record DateWindowPair(
            String filterField,
            LocalDate currentStart,
            LocalDate currentEnd,
            LocalDate prevStart,
            LocalDate prevEnd
    ) {
    }

    /** KPI 单值卡片与仪表盘查询结果（兼容无同环比、同环比与副指标返回形式） */
    public record KpiResult(
            String label,
            Object value,
            String format,
            String compareType,
            Object previousValue,
            Object delta,
            BigDecimal growthRate,
            String subLabel,
            Object subValue,
            String subFormat
    ) {
        /** 构造基础 KPI 查询结果（无同环比对比与副指标字段） */
        public KpiResult(String label, Object value, String format) {
            this(label, value, format, null, null, null, null, null, null, null);
        }

        /** 构造含同环比对比字段的 KPI 查询结果 */
        public KpiResult(
                String label,
                Object value,
                String format,
                String compareType,
                Object previousValue,
                Object delta,
                BigDecimal growthRate
        ) {
            this(label, value, format, compareType, previousValue, delta, growthRate, null, null, null);
        }
    }

    /** 折线图/柱状图单条数据序列 */
    public record ChartSeries(String field, String label, String format, List<Object> data) {
    }

    /**
     * 按字典类型编码加载启用状态的字典值与中文标签映射（空值安全返回空 Map）。
     */
    private Map<String, String> loadDictMap(String dictType) {
        if (dictType == null || dictType.isBlank()) {
            return Map.of();
        }
        List<SysDictData> items = dictDataRepository.findByDictCodeOrderByOrderNoAscIdAsc(dictType.trim());
        Map<String, String> map = new LinkedHashMap<>();
        for (SysDictData item : items) {
            if ("ACTIVE".equalsIgnoreCase(item.getStatus())) {
                map.put(item.getItemValue(), item.getLabel());
            }
        }
        return map;
    }

    /** 折线图/柱状图查询结果（categories 为中文展示标签，rawCategories 为原始编码） */
    public record ChartResult(List<String> categories, List<String> rawCategories, List<ChartSeries> series) {
        /** 兼容无 rawCategories 的构造器 */
        public ChartResult(List<String> categories, List<ChartSeries> series) {
            this(categories, categories, series);
        }
    }

    /** 饼图/漏斗图单项数据（name 为中文展示标签，rawName 为原始编码） */
    public record PieItem(String name, String rawName, Object value) {
        /** 兼容无 rawName 的构造器 */
        public PieItem(String name, Object value) {
            this(name, name, value);
        }
    }

    /** 饼图查询结果 */
    public record PieResult(String metricLabel, String format, List<PieItem> items) {
    }

    /** 表格列元数据 */
    public record ColumnMeta(String field, String label, String kind, String format, String dictType) {
        /** 兼容无 dictType 的构造器 */
        public ColumnMeta(String field, String label, String kind, String format) {
            this(field, label, kind, format, null);
        }
    }

    /** 报表表格查询结果 */
    public record TableResult(
            List<ColumnMeta> columns,
            List<Map<String, Object>> rows,
            Map<String, Map<String, String>> dictLabels
    ) {
        /** 兼容无 dictLabels 的构造器 */
        public TableResult(List<ColumnMeta> columns, List<Map<String, Object>> rows) {
            this(columns, rows, Map.of());
        }
    }

    /** 数据集在线试跑预览结果 */
    public record DatasetPreviewResult(
            String mode,
            List<ColumnMeta> columns,
            List<Map<String, Object>> rows,
            List<KpiResult> kpis
    ) {
    }
}
