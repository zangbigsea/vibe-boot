package io.vibeboot.core.bi;

import io.vibeboot.core.auth.CurrentUser;
import io.vibeboot.core.bi.model.DatasetSpec;
import io.vibeboot.core.bi.model.ReportSpec;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.JacksonConfig;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.system.entity.SysDictData;
import io.vibeboot.core.system.repository.SysDictDataRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 低代码 BI 独立报表安全查询引擎：
 * 支持明细表（DETAIL）、分组汇总表（SUMMARY，含同环比对比列）与二维交叉透视表（PIVOT），
 * 统一复用 {@link SafeQueryEngine} 的 SQL 护栏、行级数据权限与衍生指标求值能力。
 */
@Service
@RequiredArgsConstructor
public class BiReportQueryService {

    private static final int EXPORT_ROW_LIMIT = 5000;
    private static final int MAX_PIVOT_BUCKETS = 60;
    private static final int DEFAULT_PIVOT_BUCKETS = 24;
    private static final Set<String> NUMERIC_FORMATS = Set.of("number", "currency_cny", "integer", "percent");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern(JacksonConfig.DATE_PATTERN);
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern(JacksonConfig.DATETIME_PATTERN);

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final SafeQueryEngine safeQueryEngine;
    private final SysDictDataRepository dictDataRepository;

    /**
     * 执行报表查询（自动路由 DETAIL / SUMMARY / PIVOT 并注入行级数据权限与字典映射）。
     *
     * @param spec      报表定义模型
     * @param dataset   关联数据集定义模型
     * @param req       分页、筛选与排序请求
     * @param user      当前登录用户上下文
     * @param forExport 是否用于导出（导出模式放开单页上限至 5000 行）
     * @return 报表查询结果（含多级表头元数据、数据行、底部合计行与字典映射）
     */
    public ReportQueryResult executeReport(
            ReportSpec spec,
            DatasetSpec dataset,
            ReportQueryReq req,
            CurrentUser user,
            boolean forExport
    ) {
        int safePage = req != null && req.page() > 0 ? req.page() : PageConstants.DEFAULT_PAGE;
        int defaultSize = spec.getPageSize() > 0
                ? Math.min(spec.getPageSize(), PageConstants.MAX_PAGE_SIZE)
                : PageConstants.DEFAULT_PAGE_SIZE;
        int safeSize = forExport
                ? EXPORT_ROW_LIMIT
                : (req != null && req.size() > 0 ? Math.min(req.size(), PageConstants.MAX_PAGE_SIZE) : defaultSize);

        Map<String, Object> filters = req != null && req.filters() != null ? req.filters() : Map.of();
        String sortField = req != null ? req.sortField() : null;
        String sortDir = req != null ? req.sortDir() : null;

        Map<String, Map<String, String>> dictLabels = loadDictLabels(spec, dataset);
        String type = spec.getReportType() != null ? spec.getReportType().trim().toUpperCase() : "SUMMARY";

        return switch (type) {
            case "DETAIL" -> executeDetail(spec, dataset, filters, safePage, safeSize, sortField, sortDir, forExport, user, dictLabels);
            case "SUMMARY" -> executeSummary(spec, dataset, filters, safePage, safeSize, sortField, sortDir, forExport, user, dictLabels);
            case "PIVOT" -> executePivot(spec, dataset, filters, safePage, safeSize, sortField, sortDir, forExport, user, dictLabels);
            default -> throw new BizException(ErrorCode.BAD_REQUEST, "不支持的报表类型: " + spec.getReportType());
        };
    }

    /**
     * 执行明细表查询（真 SQL 分页 + 精准 COUNT(*) + 可选数值列底部求和）。
     */
    private ReportQueryResult executeDetail(
            ReportSpec spec,
            DatasetSpec dataset,
            Map<String, Object> filters,
            int page,
            int size,
            String sortField,
            String sortDir,
            boolean forExport,
            CurrentUser user,
            Map<String, Map<String, String>> dictLabels
    ) {
        if (spec.getColumns() == null || spec.getColumns().isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "明细报表缺少展示列配置");
        }

        MapSqlParameterSource params = new MapSqlParameterSource();
        String fromAndWhere = safeQueryEngine.buildFromAndWhere(dataset, filters, user, params);

        List<ReportColumnMeta> columnMetas = new ArrayList<>();
        List<String> selectExprs = new ArrayList<>();
        Map<String, String> fieldToExpr = new LinkedHashMap<>();
        Map<String, DatasetSpec.DimensionDef> dimMap = buildDimMap(dataset);

        for (ReportSpec.ReportColumnDef col : spec.getColumns()) {
            String field = BiSqlGuard.requireIdentifier(col.getField());
            DatasetSpec.DimensionDef dim = dimMap.get(field);
            String expr = dim != null ? safeQueryEngine.resolveDimensionExpr(dim) : field;
            String dictType = resolveDictType(col.getDictType(), dim);
            String label = notBlank(col.getLabel(), dim != null ? dim.getLabel() : field);
            String format = notBlank(col.getFormat(), "text");

            selectExprs.add(expr + " AS " + field);
            fieldToExpr.put(field, expr);
            columnMetas.add(toColumnMeta(col, field, label, "dimension", format, dictType));
        }

        // 统计总记录数
        String countSql = "SELECT COUNT(*) " + fromAndWhere;
        Long countVal = jdbcTemplate.queryForObject(countSql, params, Long.class);
        long total = countVal != null ? countVal : 0L;

        // 构造安全排序
        String orderBy = resolveSqlOrderBy(spec, sortField, sortDir, fieldToExpr);
        int limit = forExport ? EXPORT_ROW_LIMIT : size;
        int offset = forExport ? 0 : (page - 1) * size;

        String dataSql = "SELECT " + String.join(", ", selectExprs) + " " + fromAndWhere
                + orderBy + " LIMIT :_limit OFFSET :_offset";
        MapSqlParameterSource dataParams = new MapSqlParameterSource(params.getValues());
        dataParams.addValue("_limit", limit);
        dataParams.addValue("_offset", offset);

        List<Map<String, Object>> rawRows = jdbcTemplate.queryForList(dataSql, dataParams);
        List<Map<String, Object>> rows = new ArrayList<>(rawRows.size());
        for (Map<String, Object> raw : rawRows) {
            Map<String, Object> item = new LinkedHashMap<>();
            for (ReportColumnMeta meta : columnMetas) {
                Object val = safeQueryEngine.findCaseInsensitive(raw, meta.field());
                item.put(meta.field(), normalizeCellValue(val, meta.format()));
            }
            rows.add(item);
        }

        Map<String, Object> summaryRow = null;
        if (spec.isSummaryEnabled()) {
            summaryRow = computeDetailSummary(columnMetas, fieldToExpr, fromAndWhere, params);
        }

        return new ReportQueryResult("DETAIL", columnMetas, rows, summaryRow, total, page, size, dictLabels);
    }

    /**
     * 执行分组汇总报表查询（支持多级表头、衍生指标、同环比伴随列与精确底部合计）。
     */
    private ReportQueryResult executeSummary(
            ReportSpec spec,
            DatasetSpec dataset,
            Map<String, Object> filters,
            int page,
            int size,
            String sortField,
            String sortDir,
            boolean forExport,
            CurrentUser user,
            Map<String, Map<String, String>> dictLabels
    ) {
        if (spec.getColumns() == null || spec.getColumns().isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "汇总报表缺少展示列配置");
        }

        Map<String, DatasetSpec.DimensionDef> dimMap = buildDimMap(dataset);
        Map<String, DatasetSpec.MetricDef> metricMap = buildMetricMap(dataset);

        List<DatasetSpec.DimensionDef> selectedDims = new ArrayList<>();
        List<DatasetSpec.MetricDef> selectedMetrics = new ArrayList<>();
        List<ReportSpec.ReportColumnDef> metricColDefs = new ArrayList<>();
        List<ReportColumnMeta> columnMetas = new ArrayList<>();

        for (ReportSpec.ReportColumnDef col : spec.getColumns()) {
            String field = BiSqlGuard.requireIdentifier(col.getField());
            if (dimMap.containsKey(field)) {
                DatasetSpec.DimensionDef dim = dimMap.get(field);
                selectedDims.add(dim);
                String dictType = resolveDictType(col.getDictType(), dim);
                columnMetas.add(toColumnMeta(col, field, notBlank(col.getLabel(), dim.getLabel()), "dimension", notBlank(col.getFormat(), "text"), dictType));
                continue;
            }
            DatasetSpec.MetricDef metric = safeQueryEngine.findMetric(dataset, field);
            selectedMetrics.add(metric);
            metricColDefs.add(col);
            String mFormat = notBlank(col.getFormat(), metric.getFormat());
            String mLabel = notBlank(col.getLabel(), metric.getLabel());
            String compareType = col.getCompareType() != null ? col.getCompareType().toUpperCase() : "NONE";

            if (!"NONE".equals(compareType) && !compareType.isBlank()) {
                String groupTitle = notBlank(col.getGroupTitle(), mLabel);
                columnMetas.add(new ReportColumnMeta(
                        field, mLabel, groupTitle, notBlank(col.getAlign(), "right"),
                        col.getWidth(), col.getFixed(), "metric", mFormat, null,
                        Boolean.TRUE.equals(col.getSortable()), col.getHighlightRules()
                ));
                columnMetas.add(new ReportColumnMeta(
                        field + "__prev", comparePrevLabel(compareType), groupTitle, "right",
                        null, null, "metric", mFormat, null, false, List.of()
                ));
                columnMetas.add(new ReportColumnMeta(
                        field + "__rate", compareRateLabel(compareType), groupTitle, "right",
                        null, null, "metric", "percent", null, false, List.of()
                ));
            } else {
                columnMetas.add(toColumnMeta(col, field, mLabel, "metric", mFormat, null));
            }
        }

        List<DatasetSpec.MetricDef> baseMetrics = safeQueryEngine.resolveRequiredBaseMetrics(dataset, selectedMetrics);
        List<Map<String, Object>> currentRaw = runGroupedQuery(dataset, selectedDims, baseMetrics, filters, user, EXPORT_ROW_LIMIT);

        // 预查询所有涉及的同环比对比周期数据
        Map<String, Map<List<String>, Map<String, BigDecimal>>> compareLookupByType = new HashMap<>();
        Map<String, Map<String, BigDecimal>> compareSummaryByType = new HashMap<>();
        for (ReportSpec.ReportColumnDef mc : metricColDefs) {
            String ct = mc.getCompareType() != null ? mc.getCompareType().toUpperCase() : "NONE";
            if ("NONE".equals(ct) || ct.isBlank() || compareLookupByType.containsKey(ct)) {
                continue;
            }
            SafeQueryEngine.DateWindowPair wp = safeQueryEngine.resolveCompareWindows(dataset, filters, ct);
            if (wp == null) {
                compareLookupByType.put(ct, Map.of());
                continue;
            }
            Map<String, Object> prevFilters = safeQueryEngine.withDateWindow(filters, wp.filterField(), wp.prevStart(), wp.prevEnd());
            List<Map<String, Object>> prevRaw = runGroupedQuery(dataset, selectedDims, baseMetrics, prevFilters, user, EXPORT_ROW_LIMIT);
            Map<List<String>, Map<String, BigDecimal>> byKey = new HashMap<>();
            for (Map<String, Object> pr : prevRaw) {
                List<String> key = extractDimKey(selectedDims, pr);
                byKey.put(key, safeQueryEngine.extractBaseMetricRowValues(baseMetrics, pr, "_bm_"));
            }
            compareLookupByType.put(ct, byKey);

            if (spec.isSummaryEnabled()) {
                compareSummaryByType.put(ct, runSingleTotalQuery(dataset, baseMetrics, prevFilters, user));
            }
        }

        List<Map<String, Object>> allRows = new ArrayList<>(currentRaw.size());
        for (Map<String, Object> raw : currentRaw) {
            Map<String, BigDecimal> curBase = safeQueryEngine.extractBaseMetricRowValues(baseMetrics, raw, "_bm_");
            List<String> dimKey = extractDimKey(selectedDims, raw);
            Map<String, Object> item = new LinkedHashMap<>();

            for (DatasetSpec.DimensionDef dim : selectedDims) {
                item.put(dim.getField(), normalizeCellValue(safeQueryEngine.findCaseInsensitive(raw, dim.getField()), "text"));
            }
            for (ReportSpec.ReportColumnDef mc : metricColDefs) {
                DatasetSpec.MetricDef m = metricMap.get(mc.getField());
                BigDecimal curVal = safeQueryEngine.computeMetricValue(m, curBase);
                item.put(m.getField(), curVal);

                String ct = mc.getCompareType() != null ? mc.getCompareType().toUpperCase() : "NONE";
                if (!"NONE".equals(ct) && !ct.isBlank()) {
                    Map<List<String>, Map<String, BigDecimal>> prevMap = compareLookupByType.getOrDefault(ct, Map.of());
                    Map<String, BigDecimal> prevBase = prevMap.getOrDefault(dimKey, Map.of());
                    BigDecimal prevVal = prevBase.isEmpty() ? BigDecimal.ZERO : safeQueryEngine.computeMetricValue(m, prevBase);
                    item.put(m.getField() + "__prev", prevVal);
                    item.put(m.getField() + "__rate", calcGrowthRate(curVal, prevVal));
                }
            }
            allRows.add(item);
        }

        applyInMemorySort(allRows, spec, sortField, sortDir, columnMetas);
        long total = allRows.size();
        List<Map<String, Object>> pagedRows = slicePage(allRows, page, size, forExport);

        Map<String, Object> summaryRow = null;
        if (spec.isSummaryEnabled()) {
            Map<String, BigDecimal> totalBase = runSingleTotalQuery(dataset, baseMetrics, filters, user);
            summaryRow = new LinkedHashMap<>();
            if (!selectedDims.isEmpty()) {
                summaryRow.put(selectedDims.get(0).getField(), "合计");
            }
            for (ReportSpec.ReportColumnDef mc : metricColDefs) {
                DatasetSpec.MetricDef m = metricMap.get(mc.getField());
                BigDecimal curTotal = safeQueryEngine.computeMetricValue(m, totalBase);
                summaryRow.put(m.getField(), curTotal);
                String ct = mc.getCompareType() != null ? mc.getCompareType().toUpperCase() : "NONE";
                if (!"NONE".equals(ct) && !ct.isBlank()) {
                    Map<String, BigDecimal> prevBase = compareSummaryByType.getOrDefault(ct, Map.of());
                    BigDecimal prevTotal = prevBase.isEmpty() ? BigDecimal.ZERO : safeQueryEngine.computeMetricValue(m, prevBase);
                    summaryRow.put(m.getField() + "__prev", prevTotal);
                    summaryRow.put(m.getField() + "__rate", calcGrowthRate(curTotal, prevTotal));
                }
            }
        }

        return new ReportQueryResult("SUMMARY", columnMetas, pagedRows, summaryRow, total, page, size, dictLabels);
    }

    /**
     * 执行二维交叉透视表查询（行维度 × 列维度分桶 × 指标，自动生成多级表头、行合计与列合计）。
     */
    private ReportQueryResult executePivot(
            ReportSpec spec,
            DatasetSpec dataset,
            Map<String, Object> filters,
            int page,
            int size,
            String sortField,
            String sortDir,
            boolean forExport,
            CurrentUser user,
            Map<String, Map<String, String>> dictLabels
    ) {
        ReportSpec.PivotConfig pivot = spec.getPivotConfig();
        if (pivot == null || pivot.getRowDimensions().isEmpty()
                || pivot.getColumnDimension() == null || pivot.getColumnDimension().isBlank()
                || pivot.getMetrics().isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "交叉透视表必须配置行维度、列维度与聚合指标");
        }

        List<DatasetSpec.DimensionDef> rowDims = pivot.getRowDimensions().stream()
                .map(f -> safeQueryEngine.findDimension(dataset, f))
                .toList();
        DatasetSpec.DimensionDef colDim = safeQueryEngine.findDimension(dataset, pivot.getColumnDimension());
        List<DatasetSpec.MetricDef> pivotMetrics = pivot.getMetrics().stream()
                .map(f -> safeQueryEngine.findMetric(dataset, f))
                .toList();

        List<DatasetSpec.DimensionDef> allGroupDims = new ArrayList<>(rowDims);
        allGroupDims.add(colDim);

        List<DatasetSpec.MetricDef> baseMetrics = safeQueryEngine.resolveRequiredBaseMetrics(dataset, pivotMetrics);
        List<Map<String, Object>> rawCells = runGroupedQuery(dataset, allGroupDims, baseMetrics, filters, user, EXPORT_ROW_LIMIT);

        int maxBuckets = pivot.getMaxColumnBuckets() > 0
                ? Math.min(pivot.getMaxColumnBuckets(), MAX_PIVOT_BUCKETS)
                : DEFAULT_PIVOT_BUCKETS;

        // 提取排序去重后的列维度分桶
        TreeSet<String> bucketSet = new TreeSet<>();
        for (Map<String, Object> raw : rawCells) {
            Object bVal = safeQueryEngine.findCaseInsensitive(raw, colDim.getField());
            bucketSet.add(bVal != null ? String.valueOf(bVal) : "-");
        }
        List<String> buckets = bucketSet.stream().limit(maxBuckets).toList();

        // 按行维度聚合透视单元格
        Map<List<String>, Map<String, Map<String, BigDecimal>>> rowBucketMatrix = new LinkedHashMap<>();
        Map<List<String>, Map<String, Object>> rowDimRawMap = new LinkedHashMap<>();
        for (Map<String, Object> raw : rawCells) {
            List<String> rowKey = extractDimKey(rowDims, raw);
            rowDimRawMap.putIfAbsent(rowKey, raw);

            Object bVal = safeQueryEngine.findCaseInsensitive(raw, colDim.getField());
            String bucket = bVal != null ? String.valueOf(bVal) : "-";
            if (!buckets.contains(bucket)) {
                continue;
            }
            Map<String, BigDecimal> cellBase = safeQueryEngine.extractBaseMetricRowValues(baseMetrics, raw, "_bm_");
            rowBucketMatrix.computeIfAbsent(rowKey, k -> new LinkedHashMap<>()).put(bucket, cellBase);
        }

        // 组装多级表头列元数据
        List<ReportColumnMeta> columnMetas = new ArrayList<>();
        for (DatasetSpec.DimensionDef rd : rowDims) {
            columnMetas.add(new ReportColumnMeta(
                    rd.getField(), rd.getLabel(), null, "center", null, "left",
                    "dimension", "text", rd.getDictType(), true, List.of()
            ));
        }

        Map<String, String> colDictMap = colDim.getDictType() != null
                ? dictLabels.getOrDefault(colDim.getDictType(), Map.of())
                : Map.of();

        for (int bIdx = 0; bIdx < buckets.size(); bIdx++) {
            String bucket = buckets.get(bIdx);
            String bucketLabel = colDictMap.getOrDefault(bucket, bucket);
            for (DatasetSpec.MetricDef pm : pivotMetrics) {
                String colKey = "p_" + bIdx + "_" + pm.getField();
                String groupTitle = pivotMetrics.size() == 1 ? pm.getLabel() : bucketLabel;
                String colLabel = pivotMetrics.size() == 1 ? bucketLabel : pm.getLabel();
                columnMetas.add(new ReportColumnMeta(
                        colKey, colLabel, groupTitle, "right", 130, null,
                        "metric", pm.getFormat(), null, true, List.of()
                ));
            }
        }

        if (pivot.isShowRowTotal()) {
            for (DatasetSpec.MetricDef pm : pivotMetrics) {
                String totalKey = "total_" + pm.getField();
                String groupTitle = pivotMetrics.size() > 1 ? "行合计" : null;
                String colLabel = pivotMetrics.size() > 1 ? pm.getLabel() : pm.getLabel() + "(合计)";
                columnMetas.add(new ReportColumnMeta(
                        totalKey, colLabel, groupTitle, "right", 140, "right",
                        "metric", pm.getFormat(), null, true, List.of()
                ));
            }
        }

        // 组装行数据并同步累加列合计基础指标
        Map<String, Map<String, BigDecimal>> colTotalBaseByBucket = new LinkedHashMap<>();
        Map<String, BigDecimal> grandTotalBase = new HashMap<>();
        List<Map<String, Object>> allRows = new ArrayList<>(rowBucketMatrix.size());

        for (Map.Entry<List<String>, Map<String, Map<String, BigDecimal>>> entry : rowBucketMatrix.entrySet()) {
            List<String> rowKey = entry.getKey();
            Map<String, Object> rawDimSample = rowDimRawMap.get(rowKey);
            Map<String, Map<String, BigDecimal>> bucketMap = entry.getValue();

            Map<String, Object> rowItem = new LinkedHashMap<>();
            for (DatasetSpec.DimensionDef rd : rowDims) {
                rowItem.put(rd.getField(), normalizeCellValue(safeQueryEngine.findCaseInsensitive(rawDimSample, rd.getField()), "text"));
            }

            Map<String, BigDecimal> rowTotalBase = new HashMap<>();
            for (int bIdx = 0; bIdx < buckets.size(); bIdx++) {
                String bucket = buckets.get(bIdx);
                Map<String, BigDecimal> cellBase = bucketMap.getOrDefault(bucket, Map.of());

                // 累加行合计与列合计的基础指标
                Map<String, BigDecimal> bucketTotalBase = colTotalBaseByBucket.computeIfAbsent(bucket, k -> new HashMap<>());
                for (DatasetSpec.MetricDef bm : baseMetrics) {
                    BigDecimal val = cellBase.getOrDefault(bm.getField(), BigDecimal.ZERO);
                    rowTotalBase.merge(bm.getField(), val, BigDecimal::add);
                    bucketTotalBase.merge(bm.getField(), val, BigDecimal::add);
                    grandTotalBase.merge(bm.getField(), val, BigDecimal::add);
                }

                for (DatasetSpec.MetricDef pm : pivotMetrics) {
                    String colKey = "p_" + bIdx + "_" + pm.getField();
                    BigDecimal val = cellBase.isEmpty() ? BigDecimal.ZERO : safeQueryEngine.computeMetricValue(pm, cellBase);
                    rowItem.put(colKey, val);
                }
            }

            if (pivot.isShowRowTotal()) {
                for (DatasetSpec.MetricDef pm : pivotMetrics) {
                    rowItem.put("total_" + pm.getField(), safeQueryEngine.computeMetricValue(pm, rowTotalBase));
                }
            }
            allRows.add(rowItem);
        }

        applyInMemorySort(allRows, spec, sortField, sortDir, columnMetas);
        long total = allRows.size();
        List<Map<String, Object>> pagedRows = slicePage(allRows, page, size, forExport);

        Map<String, Object> summaryRow = null;
        if (pivot.isShowColTotal() || spec.isSummaryEnabled()) {
            summaryRow = new LinkedHashMap<>();
            summaryRow.put(rowDims.get(0).getField(), "合计");
            for (int bIdx = 0; bIdx < buckets.size(); bIdx++) {
                String bucket = buckets.get(bIdx);
                Map<String, BigDecimal> bBase = colTotalBaseByBucket.getOrDefault(bucket, Map.of());
                for (DatasetSpec.MetricDef pm : pivotMetrics) {
                    summaryRow.put("p_" + bIdx + "_" + pm.getField(),
                            bBase.isEmpty() ? BigDecimal.ZERO : safeQueryEngine.computeMetricValue(pm, bBase));
                }
            }
            if (pivot.isShowRowTotal()) {
                for (DatasetSpec.MetricDef pm : pivotMetrics) {
                    summaryRow.put("total_" + pm.getField(), safeQueryEngine.computeMetricValue(pm, grandTotalBase));
                }
            }
        }

        return new ReportQueryResult("PIVOT", columnMetas, pagedRows, summaryRow, total, page, size, dictLabels);
    }

    private List<Map<String, Object>> runGroupedQuery(
            DatasetSpec dataset,
            List<DatasetSpec.DimensionDef> dims,
            List<DatasetSpec.MetricDef> baseMetrics,
            Map<String, Object> filters,
            CurrentUser user,
            int limit
    ) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String fromAndWhere = safeQueryEngine.buildFromAndWhere(dataset, filters, user, params);
        AtomicInteger mcCounter = new AtomicInteger(0);

        List<String> selectExprs = new ArrayList<>();
        List<String> groupByExprs = new ArrayList<>();
        for (DatasetSpec.DimensionDef dim : dims) {
            String expr = safeQueryEngine.resolveDimensionExpr(dim);
            String alias = BiSqlGuard.requireIdentifier(dim.getField());
            selectExprs.add(expr + " AS " + alias);
            groupByExprs.add(expr);
        }
        for (int i = 0; i < baseMetrics.size(); i++) {
            selectExprs.add(safeQueryEngine.buildMetricExpr(baseMetrics.get(i), params, mcCounter) + " AS _bm_" + i);
        }

        StringBuilder sql = new StringBuilder("SELECT ")
                .append(String.join(", ", selectExprs))
                .append(" ")
                .append(fromAndWhere);
        if (!groupByExprs.isEmpty()) {
            sql.append(" GROUP BY ").append(String.join(", ", groupByExprs));
            sql.append(" ORDER BY ").append(groupByExprs.get(0)).append(" ASC");
        }
        sql.append(" LIMIT ").append(Math.max(1, limit));
        return jdbcTemplate.queryForList(sql.toString(), params);
    }

    private Map<String, BigDecimal> runSingleTotalQuery(
            DatasetSpec dataset,
            List<DatasetSpec.MetricDef> baseMetrics,
            Map<String, Object> filters,
            CurrentUser user
    ) {
        if (baseMetrics.isEmpty()) {
            return Map.of();
        }
        MapSqlParameterSource params = new MapSqlParameterSource();
        String fromAndWhere = safeQueryEngine.buildFromAndWhere(dataset, filters, user, params);
        AtomicInteger mcCounter = new AtomicInteger(0);
        StringBuilder select = new StringBuilder("SELECT ");
        for (int i = 0; i < baseMetrics.size(); i++) {
            if (i > 0) {
                select.append(", ");
            }
            select.append(safeQueryEngine.buildMetricExpr(baseMetrics.get(i), params, mcCounter)).append(" AS _bm_").append(i);
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(select + " " + fromAndWhere, params);
        if (rows.isEmpty()) {
            return Map.of();
        }
        return safeQueryEngine.extractBaseMetricRowValues(baseMetrics, rows.get(0), "_bm_");
    }

    private Map<String, Object> computeDetailSummary(
            List<ReportColumnMeta> columnMetas,
            Map<String, String> fieldToExpr,
            String fromAndWhere,
            MapSqlParameterSource params
    ) {
        List<String> sumSelects = new ArrayList<>();
        List<String> sumFields = new ArrayList<>();
        for (ReportColumnMeta meta : columnMetas) {
            if (NUMERIC_FORMATS.contains(meta.format())) {
                String expr = fieldToExpr.get(meta.field());
                sumSelects.add("SUM(" + expr + ") AS " + meta.field());
                sumFields.add(meta.field());
            }
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        if (!columnMetas.isEmpty()) {
            summary.put(columnMetas.get(0).field(), "合计");
        }
        if (sumSelects.isEmpty()) {
            return summary;
        }
        String sql = "SELECT " + String.join(", ", sumSelects) + " " + fromAndWhere;
        List<Map<String, Object>> res = jdbcTemplate.queryForList(sql, params);
        if (!res.isEmpty()) {
            Map<String, Object> raw = res.get(0);
            for (String f : sumFields) {
                summary.put(f, safeQueryEngine.toBigDecimal(safeQueryEngine.findCaseInsensitive(raw, f)));
            }
        }
        return summary;
    }

    private Map<String, Map<String, String>> loadDictLabels(ReportSpec spec, DatasetSpec dataset) {
        Set<String> dictTypes = new LinkedHashSet<>();
        if (spec.getColumns() != null) {
            for (ReportSpec.ReportColumnDef col : spec.getColumns()) {
                if (col.getDictType() != null && !col.getDictType().isBlank()) {
                    dictTypes.add(col.getDictType().trim());
                }
            }
        }
        if (dataset.getDimensions() != null) {
            for (DatasetSpec.DimensionDef d : dataset.getDimensions()) {
                if (d.getDictType() != null && !d.getDictType().isBlank()) {
                    dictTypes.add(d.getDictType().trim());
                }
            }
        }
        Map<String, Map<String, String>> result = new LinkedHashMap<>();
        for (String code : dictTypes) {
            List<SysDictData> items = dictDataRepository.findByDictCodeOrderByOrderNoAscIdAsc(code);
            Map<String, String> map = new LinkedHashMap<>();
            for (SysDictData item : items) {
                if ("ACTIVE".equalsIgnoreCase(item.getStatus())) {
                    map.put(item.getItemValue(), item.getLabel());
                }
            }
            result.put(code, map);
        }
        return result;
    }

    private String resolveSqlOrderBy(
            ReportSpec spec,
            String sortField,
            String sortDir,
            Map<String, String> fieldToExpr
    ) {
        String targetField = sortField;
        String targetDir = sortDir;
        if ((targetField == null || targetField.isBlank()) && spec.getDefaultSort() != null) {
            targetField = spec.getDefaultSort().getField();
            targetDir = spec.getDefaultSort().getDirection();
        }
        if (targetField != null && fieldToExpr.containsKey(targetField)) {
            String dir = "DESC".equalsIgnoreCase(targetDir) ? "DESC" : "ASC";
            return " ORDER BY " + fieldToExpr.get(targetField) + " " + dir;
        }
        if (!fieldToExpr.isEmpty()) {
            String firstExpr = fieldToExpr.values().iterator().next();
            return " ORDER BY " + firstExpr + " ASC";
        }
        return "";
    }

    private void applyInMemorySort(
            List<Map<String, Object>> rows,
            ReportSpec spec,
            String sortField,
            String sortDir,
            List<ReportColumnMeta> columnMetas
    ) {
        String targetField = sortField;
        String targetDir = sortDir;
        if ((targetField == null || targetField.isBlank()) && spec.getDefaultSort() != null) {
            targetField = spec.getDefaultSort().getField();
            targetDir = spec.getDefaultSort().getDirection();
        }
        if (targetField == null || targetField.isBlank()) {
            return;
        }
        final String finalField = targetField;
        boolean allowed = columnMetas.stream().anyMatch(c -> c.field().equals(finalField));
        if (!allowed) {
            return;
        }
        boolean desc = "DESC".equalsIgnoreCase(targetDir);
        rows.sort((a, b) -> {
            int cmp = compareValues(a.get(finalField), b.get(finalField));
            return desc ? -cmp : cmp;
        });
    }

    private int compareValues(Object a, Object b) {
        if (a == null && b == null) {
            return 0;
        }
        if (a == null) {
            return -1;
        }
        if (b == null) {
            return 1;
        }
        if (a instanceof Number || b instanceof Number) {
            return safeQueryEngine.toBigDecimal(a).compareTo(safeQueryEngine.toBigDecimal(b));
        }
        return String.valueOf(a).compareTo(String.valueOf(b));
    }

    private List<Map<String, Object>> slicePage(List<Map<String, Object>> allRows, int page, int size, boolean forExport) {
        if (forExport) {
            return allRows.size() > EXPORT_ROW_LIMIT ? allRows.subList(0, EXPORT_ROW_LIMIT) : allRows;
        }
        int fromIdx = (page - 1) * size;
        if (fromIdx >= allRows.size()) {
            return List.of();
        }
        int toIdx = Math.min(fromIdx + size, allRows.size());
        return allRows.subList(fromIdx, toIdx);
    }

    private List<String> extractDimKey(List<DatasetSpec.DimensionDef> dims, Map<String, Object> raw) {
        List<String> key = new ArrayList<>(dims.size());
        for (DatasetSpec.DimensionDef dim : dims) {
            Object val = safeQueryEngine.findCaseInsensitive(raw, dim.getField());
            key.add(val != null ? String.valueOf(val) : "");
        }
        return key;
    }

    private BigDecimal calcGrowthRate(BigDecimal cur, BigDecimal prev) {
        if (prev == null || prev.compareTo(BigDecimal.ZERO) == 0) {
            return null;
        }
        return cur.subtract(prev).divide(prev.abs(), 4, RoundingMode.HALF_UP);
    }

    private Object normalizeCellValue(Object val, String format) {
        if (val == null) {
            return null;
        }
        if (val instanceof LocalDate ld) {
            return DATE_FMT.format(ld);
        }
        if (val instanceof LocalDateTime ldt) {
            return "date".equals(format) ? DATE_FMT.format(ldt) : DATETIME_FMT.format(ldt);
        }
        if (val instanceof Date d) {
            return DATE_FMT.format(d.toLocalDate());
        }
        if (val instanceof Timestamp ts) {
            LocalDateTime ldt = ts.toLocalDateTime();
            return "date".equals(format) ? DATE_FMT.format(ldt) : DATETIME_FMT.format(ldt);
        }
        return val;
    }

    private Map<String, DatasetSpec.DimensionDef> buildDimMap(DatasetSpec dataset) {
        Map<String, DatasetSpec.DimensionDef> map = new LinkedHashMap<>();
        if (dataset.getDimensions() != null) {
            dataset.getDimensions().forEach(d -> map.put(d.getField(), d));
        }
        return map;
    }

    private Map<String, DatasetSpec.MetricDef> buildMetricMap(DatasetSpec dataset) {
        Map<String, DatasetSpec.MetricDef> map = new LinkedHashMap<>();
        if (dataset.getMetrics() != null) {
            dataset.getMetrics().forEach(m -> map.put(m.getField(), m));
        }
        return map;
    }

    private ReportColumnMeta toColumnMeta(
            ReportSpec.ReportColumnDef col,
            String field,
            String label,
            String kind,
            String format,
            String dictType
    ) {
        return new ReportColumnMeta(
                field,
                label,
                col.getGroupTitle() != null && !col.getGroupTitle().isBlank() ? col.getGroupTitle().trim() : null,
                notBlank(col.getAlign(), "metric".equals(kind) ? "right" : "left"),
                col.getWidth(),
                col.getFixed(),
                kind,
                format,
                dictType,
                Boolean.TRUE.equals(col.getSortable()),
                col.getHighlightRules() != null ? col.getHighlightRules() : List.of()
        );
    }

    private String resolveDictType(String colDict, DatasetSpec.DimensionDef dim) {
        if (colDict != null && !colDict.isBlank()) {
            return colDict.trim();
        }
        return dim != null && dim.getDictType() != null && !dim.getDictType().isBlank()
                ? dim.getDictType().trim()
                : null;
    }

    private String notBlank(String candidate, String fallback) {
        return candidate != null && !candidate.isBlank() ? candidate.trim() : fallback;
    }

    private String comparePrevLabel(String ct) {
        return switch (ct) {
            case "YOY" -> "去年同期";
            case "MOM" -> "上月同期";
            default -> "上期值";
        };
    }

    private String compareRateLabel(String ct) {
        return switch (ct) {
            case "YOY" -> "同比";
            case "MOM" -> "环比";
            default -> "变化率";
        };
    }

    /** 报表动态查询请求 */
    public record ReportQueryReq(
            int page,
            int size,
            Map<String, Object> filters,
            String sortField,
            String sortDir
    ) {
    }

    /** 报表渲染列元数据 */
    public record ReportColumnMeta(
            String field,
            String label,
            String groupTitle,
            String align,
            Integer width,
            String fixed,
            String kind,
            String format,
            String dictType,
            boolean sortable,
            List<ReportSpec.HighlightRule> highlightRules
    ) {
    }

    /** 报表查询结果（含多级表头元数据、行数据、合计行与字典映射） */
    public record ReportQueryResult(
            String reportType,
            List<ReportColumnMeta> columns,
            List<Map<String, Object>> rows,
            Map<String, Object> summaryRow,
            long total,
            int page,
            int size,
            Map<String, Map<String, String>> dictLabels
    ) {
    }
}
