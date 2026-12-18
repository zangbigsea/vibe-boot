package io.vibeboot.core.bi;

import io.vibeboot.core.auth.CurrentUser;
import io.vibeboot.core.auth.CurrentUserService;
import io.vibeboot.core.auth.DataScopeType;
import io.vibeboot.core.bi.model.DashboardSpec;
import io.vibeboot.core.bi.model.DatasetSpec;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.util.TablesNamesFinder;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

/**
 * 声明式 BI 安全查询引擎：
 * 1. 所有物理表名、列名均通过白名单与标识符正则校验，杜绝 SQL 注入；
 * 2. {@code safe_sql} 模式经 JSqlParser 解析 AST，强制仅允许单条只读 SELECT 且禁止访问敏感权限表；
 * 3. 自动结合 {@link CurrentUserService} 注入行级数据权限（ALL / DEPT_AND_CHILD / DEPT / SELF）与筛选参数。
 */
@Service
@RequiredArgsConstructor
public class SafeQueryEngine {

    private static final Pattern IDENTIFIER_PATTERN = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]*$");
    private static final Set<String> FORBIDDEN_TABLES = Set.of(
            "sys_user", "sys_role", "sys_user_role", "sys_role_menu", "sys_audit_log"
    );
    private static final Set<String> ALLOWED_AGGS = Set.of("SUM", "COUNT", "AVG", "MIN", "MAX");

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final CurrentUserService currentUserService;
    private final BiRegistry biRegistry;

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
        DatasetSpec dataset = biRegistry.getDataset(widget.getDataset());
        MapSqlParameterSource params = new MapSqlParameterSource();
        String fromAndWhere = buildFromAndWhere(dataset, filters, user, params);

        return switch (widget.getType()) {
            case "kpi" -> queryKpi(dataset, widget, fromAndWhere, params);
            case "bar", "line" -> queryBarOrLine(dataset, widget, fromAndWhere, params);
            case "pie" -> queryPie(dataset, widget, fromAndWhere, params);
            case "table" -> queryTable(dataset, widget, fromAndWhere, params);
            default -> throw new BizException(ErrorCode.BAD_REQUEST, "不支持的 BI 组件类型: " + widget.getType());
        };
    }

    /**
     * 执行单值 KPI 指标聚合查询。
     */
    private KpiResult queryKpi(
            DatasetSpec dataset,
            DashboardSpec.WidgetSpec widget,
            String fromAndWhere,
            MapSqlParameterSource params
    ) {
        DatasetSpec.MetricDef metric = findMetric(dataset, widget.getMetric());
        String sql = "SELECT " + buildMetricExpr(metric) + " AS val " + fromAndWhere;
        Object rawVal = jdbcTemplate.queryForObject(sql, params, Object.class);
        Object normalized = rawVal == null ? BigDecimal.ZERO : rawVal;
        return new KpiResult(metric.getLabel(), normalized, metric.getFormat());
    }

    /**
     * 执行柱状图或折线图分组聚合查询。
     */
    private ChartResult queryBarOrLine(
            DatasetSpec dataset,
            DashboardSpec.WidgetSpec widget,
            String fromAndWhere,
            MapSqlParameterSource params
    ) {
        DatasetSpec.DimensionDef dim = findDimension(dataset, widget.getXAxis());
        String dimSql = resolveDimensionExpr(dim);

        List<DatasetSpec.MetricDef> metrics = widget.getSeries().stream()
                .map(s -> findMetric(dataset, s))
                .toList();
        if (metrics.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "图表组件缺少 series 指标配置: " + widget.getId());
        }

        StringBuilder select = new StringBuilder("SELECT ").append(dimSql).append(" AS category");
        for (int i = 0; i < metrics.size(); i++) {
            select.append(", ").append(buildMetricExpr(metrics.get(i))).append(" AS m").append(i);
        }
        String sql = select + " " + fromAndWhere + " GROUP BY " + dimSql + " ORDER BY category ASC";

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, params);
        List<String> categories = new ArrayList<>();
        List<List<Object>> seriesData = new ArrayList<>();
        for (int i = 0; i < metrics.size(); i++) {
            seriesData.add(new ArrayList<>());
        }

        for (Map<String, Object> row : rows) {
            categories.add(String.valueOf(row.get("category")));
            for (int i = 0; i < metrics.size(); i++) {
                Object val = row.get("m" + i);
                seriesData.get(i).add(val == null ? 0 : val);
            }
        }

        List<ChartSeries> series = new ArrayList<>();
        for (int i = 0; i < metrics.size(); i++) {
            DatasetSpec.MetricDef m = metrics.get(i);
            series.add(new ChartSeries(m.getField(), m.getLabel(), m.getFormat(), seriesData.get(i)));
        }
        return new ChartResult(categories, series);
    }

    /**
     * 执行饼图分组聚合查询。
     */
    private PieResult queryPie(
            DatasetSpec dataset,
            DashboardSpec.WidgetSpec widget,
            String fromAndWhere,
            MapSqlParameterSource params
    ) {
        DatasetSpec.DimensionDef dim = findDimension(dataset, widget.getDimension());
        DatasetSpec.MetricDef metric = findMetric(dataset, widget.getMetric());
        String dimSql = resolveDimensionExpr(dim);

        String sql = "SELECT " + dimSql + " AS name, " + buildMetricExpr(metric) + " AS val "
                + fromAndWhere + " GROUP BY " + dimSql + " ORDER BY val DESC";

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, params);
        List<PieItem> items = rows.stream()
                .map(r -> new PieItem(String.valueOf(r.get("name")), r.get("val") == null ? 0 : r.get("val")))
                .toList();
        return new PieResult(metric.getLabel(), metric.getFormat(), items);
    }

    /**
     * 执行明细/汇总表格查询（自动支持维度与指标混排分组，上限 2000 行）。
     */
    public TableResult queryTable(
            DatasetSpec dataset,
            DashboardSpec.WidgetSpec widget,
            String fromAndWhere,
            MapSqlParameterSource params
    ) {
        List<ColumnMeta> columnMetas = new ArrayList<>();
        List<String> selectExprs = new ArrayList<>();
        List<String> groupByExprs = new ArrayList<>();
        boolean hasMetric = false;

        for (String colField : widget.getColumns()) {
            Optional<DatasetSpec.DimensionDef> dimOpt = dataset.getDimensions().stream()
                    .filter(d -> d.getField().equals(colField))
                    .findFirst();
            if (dimOpt.isPresent()) {
                DatasetSpec.DimensionDef dim = dimOpt.get();
                String expr = resolveDimensionExpr(dim);
                String safeAlias = requireIdentifier(dim.getField());
                selectExprs.add(expr + " AS " + safeAlias);
                groupByExprs.add(expr);
                columnMetas.add(new ColumnMeta(dim.getField(), dim.getLabel(), "dimension", "text"));
                continue;
            }
            DatasetSpec.MetricDef metric = findMetric(dataset, colField);
            hasMetric = true;
            String safeAlias = requireIdentifier(metric.getField());
            selectExprs.add(buildMetricExpr(metric) + " AS " + safeAlias);
            columnMetas.add(new ColumnMeta(metric.getField(), metric.getLabel(), "metric", metric.getFormat()));
        }

        if (selectExprs.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "表格组件缺少 columns 配置: " + widget.getId());
        }

        StringBuilder sql = new StringBuilder("SELECT ")
                .append(String.join(", ", selectExprs))
                .append(" ")
                .append(fromAndWhere);

        if (hasMetric && !groupByExprs.isEmpty()) {
            sql.append(" GROUP BY ").append(String.join(", ", groupByExprs));
        }
        if (!groupByExprs.isEmpty()) {
            sql.append(" ORDER BY ").append(groupByExprs.get(0)).append(" ASC");
        }
        sql.append(" LIMIT 2000");

        List<Map<String, Object>> rawRows = jdbcTemplate.queryForList(sql.toString(), params);
        // 统一将 JDBC 返回的大小写列名映射回逻辑 field 名称
        List<Map<String, Object>> normalizedRows = new ArrayList<>(rawRows.size());
        for (Map<String, Object> raw : rawRows) {
            Map<String, Object> item = new LinkedHashMap<>();
            for (ColumnMeta meta : columnMetas) {
                Object val = findCaseInsensitive(raw, meta.field());
                item.put(meta.field(), val);
            }
            normalizedRows.add(item);
        }
        return new TableResult(columnMetas, normalizedRows);
    }

    /**
     * 构造安全 FROM 子句、逻辑删除保护、数据权限过滤及全局筛选条件。
     */
    private String buildFromAndWhere(
            DatasetSpec dataset,
            Map<String, Object> filters,
            CurrentUser user,
            MapSqlParameterSource params
    ) {
        StringBuilder sb = new StringBuilder();
        DatasetSpec.SourceConfig src = dataset.getSource();
        if ("table".equalsIgnoreCase(src.getType())) {
            String table = requireSafeTable(src.getTable());
            sb.append("FROM ").append(table).append(" WHERE deleted = false");
        } else if ("safe_sql".equalsIgnoreCase(src.getType())) {
            String safeSql = validateSafeSql(src.getSql());
            sb.append("FROM (").append(safeSql).append(") _bi_src WHERE 1=1");
        } else {
            throw new BizException(ErrorCode.BAD_REQUEST, "不支持的数据源类型: " + src.getType());
        }

        // 注入行级数据权限（不可被前端或配置绕过）
        DatasetSpec.DataScopeConfig ds = dataset.getDataScope();
        if (ds != null && ds.isEnabled() && user.dataScope() != DataScopeType.ALL) {
            String deptCol = requireIdentifier(ds.getDeptColumn());
            String userCol = requireIdentifier(ds.getUserColumn());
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
        if (filters != null && !filters.isEmpty()) {
            for (DatasetSpec.FilterDef f : dataset.getFilters()) {
                Object val = filters.get(f.getField());
                if (isBlankFilterValue(val)) {
                    continue;
                }
                String col = requireIdentifier(f.getColumn() != null ? f.getColumn() : f.getField());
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
            if (!list.isEmpty()) start = list.get(0);
            if (list.size() > 1) end = list.get(1);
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
     * 使用 JSqlParser 校验 safe_sql：强制仅允许单条 PlainSelect 且禁止读取敏感权限表。
     */
    private String validateSafeSql(String sql) {
        if (sql == null || sql.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "safe_sql 模式下 sql 不能为空");
        }
        try {
            Statement stmt = CCJSqlParserUtil.parse(sql);
            if (!(stmt instanceof PlainSelect)) {
                throw new BizException(ErrorCode.FORBIDDEN, "safe_sql 仅允许单条只读 SELECT 查询");
            }
            TablesNamesFinder finder = new TablesNamesFinder();
            Set<String> tables = finder.getTables(stmt);
            for (String table : tables) {
                if (FORBIDDEN_TABLES.contains(table.toLowerCase())) {
                    throw new BizException(ErrorCode.FORBIDDEN, "safe_sql 禁止访问系统敏感表: " + table);
                }
            }
            return sql.trim().replaceAll(";+$", "");
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "safe_sql 解析失败: " + ex.getMessage());
        }
    }

    /**
     * 校验表名合法性并阻断系统敏感表直连查询。
     */
    private String requireSafeTable(String table) {
        String id = requireIdentifier(table);
        if (FORBIDDEN_TABLES.contains(id.toLowerCase())) {
            throw new BizException(ErrorCode.FORBIDDEN, "禁止通过数据集直接查询系统敏感表: " + id);
        }
        return id;
    }

    /**
     * 严格校验 SQL 标识符（仅允许字母、数字与下划线）。
     */
    private String requireIdentifier(String identifier) {
        if (identifier == null || !IDENTIFIER_PATTERN.matcher(identifier).matches()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "非法 SQL 标识符: " + identifier);
        }
        return identifier;
    }

    /**
     * 解析维度 SQL 表达式（优先使用 expr，否则使用经过校验的物理列名）。
     */
    private String resolveDimensionExpr(DatasetSpec.DimensionDef dim) {
        if (dim.getExpr() != null && !dim.getExpr().isBlank()) {
            String expr = dim.getExpr().trim();
            if (expr.contains(";") || expr.contains("--") || expr.contains("/*")) {
                throw new BizException(ErrorCode.BAD_REQUEST, "维度表达式包含非法字符: " + dim.getField());
            }
            return expr;
        }
        return requireIdentifier(dim.getColumn() != null ? dim.getColumn() : dim.getField());
    }

    /**
     * 构造白名单校验后的指标聚合 SQL 表达式。
     */
    private String buildMetricExpr(DatasetSpec.MetricDef metric) {
        String agg = metric.getAgg() != null ? metric.getAgg().toUpperCase() : "";
        if (!ALLOWED_AGGS.contains(agg)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不支持的聚合函数: " + metric.getAgg());
        }
        String col = requireIdentifier(metric.getColumn());
        return agg + "(" + col + ")";
    }

    private DatasetSpec.DimensionDef findDimension(DatasetSpec dataset, String field) {
        return dataset.getDimensions().stream()
                .filter(d -> d.getField().equals(field))
                .findFirst()
                .orElseThrow(() -> new BizException(ErrorCode.BAD_REQUEST, "未找到维度定义: " + field));
    }

    private DatasetSpec.MetricDef findMetric(DatasetSpec dataset, String field) {
        return dataset.getMetrics().stream()
                .filter(m -> m.getField().equals(field))
                .findFirst()
                .orElseThrow(() -> new BizException(ErrorCode.BAD_REQUEST, "未找到指标定义: " + field));
    }

    private boolean isBlankFilterValue(Object val) {
        if (val == null) return true;
        if (val instanceof String s) return s.isBlank();
        if (val instanceof Collection<?> c) return c.isEmpty();
        return false;
    }

    private Object coerceDateOrRaw(Object val) {
        if (val instanceof String s && s.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
            return LocalDate.parse(s);
        }
        return val;
    }

    private Object findCaseInsensitive(Map<String, Object> map, String key) {
        if (map.containsKey(key)) return map.get(key);
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (e.getKey().equalsIgnoreCase(key)) {
                return e.getValue();
            }
        }
        return null;
    }

    /** KPI 单值卡片查询结果 */
    public record KpiResult(String label, Object value, String format) {
    }

    /** 折线图/柱状图单条数据序列 */
    public record ChartSeries(String field, String label, String format, List<Object> data) {
    }

    /** 折线图/柱状图查询结果 */
    public record ChartResult(List<String> categories, List<ChartSeries> series) {
    }

    /** 饼图单项数据 */
    public record PieItem(String name, Object value) {
    }

    /** 饼图查询结果 */
    public record PieResult(String metricLabel, String format, List<PieItem> items) {
    }

    /** 表格列元数据 */
    public record ColumnMeta(String field, String label, String kind, String format) {
    }

    /** 报表表格查询结果 */
    public record TableResult(List<ColumnMeta> columns, List<Map<String, Object>> rows) {
    }
}
