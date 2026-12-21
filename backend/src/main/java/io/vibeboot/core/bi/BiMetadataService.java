package io.vibeboot.core.bi;

import io.vibeboot.core.bi.model.DatasetSpec;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.*;

/**
 * 低代码 BI 主库元数据探测服务：
 * 自动扫描当前系统主库的业务表与视图（屏蔽 {@code sys_*} / {@code bi_*} / {@code flyway_*} 等敏感表），
 * 并支持探测物理表列结构及 {@code safe_sql} 结果集字段元数据。
 */
@Service
@RequiredArgsConstructor
public class BiMetadataService {

    private static final Set<String> AUDIT_SKIP_COLUMNS = Set.of(
            "id", "created_at", "updated_at", "created_by", "updated_by", "deleted", "dept_id", "owner_id"
    );

    private final DataSource dataSource;
    private final NamedParameterJdbcTemplate jdbcTemplate;

    /**
     * 扫描当前系统主库允许建模的业务表与视图清单。
     *
     * @return 业务表/视图元数据列表
     */
    public List<TableMetaVO> listBusinessTables() {
        List<TableMetaVO> tables = new ArrayList<>();
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String catalog = conn.getCatalog();
            String schema = conn.getSchema();
            try (ResultSet rs = meta.getTables(catalog, schema, "%", new String[]{"TABLE", "VIEW"})) {
                while (rs.next()) {
                    String name = rs.getString("TABLE_NAME");
                    if (name == null || BiSqlGuard.isForbiddenTable(name)) {
                        continue;
                    }
                    String tableType = rs.getString("TABLE_TYPE");
                    String remarks = rs.getString("REMARKS");
                    tables.add(new TableMetaVO(name.toLowerCase(), tableType, remarks != null ? remarks : ""));
                }
            }
        } catch (SQLException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "扫描数据库表元数据失败", e.getMessage());
        }
        tables.sort(Comparator.comparing(TableMetaVO::tableName));
        return tables;
    }

    /**
     * 读取指定业务表或视图的列元数据，并给出推荐建模角色（DATE / METRIC / DIMENSION）。
     *
     * @param tableName 业务表或视图名称
     * @return 列元数据列表
     */
    public List<ColumnMetaVO> listTableColumns(String tableName) {
        String safeTable = BiSqlGuard.requireSafeTable(tableName);
        List<ColumnMetaVO> columns = new ArrayList<>();
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String catalog = conn.getCatalog();
            String schema = conn.getSchema();
            readColumns(meta, catalog, schema, safeTable, columns);
            if (columns.isEmpty()) {
                readColumns(meta, catalog, schema, safeTable.toUpperCase(), columns);
            }
        } catch (SQLException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "读取数据表列信息失败", e.getMessage());
        }
        if (columns.isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, "未找到数据表或视图: " + safeTable);
        }
        return columns;
    }

    /**
     * 检测指定业务表是否包含某物理列（用于兼容无逻辑删除列的视图或业务表）。
     *
     * @param tableName  业务表名
     * @param columnName 列名
     * @return 是否存在该列
     */
    public boolean hasColumn(String tableName, String columnName) {
        String safeTable = BiSqlGuard.requireSafeTable(tableName);
        String safeCol = BiSqlGuard.requireIdentifier(columnName);
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String catalog = conn.getCatalog();
            String schema = conn.getSchema();
            if (existsColumn(meta, catalog, schema, safeTable, safeCol)) {
                return true;
            }
            return existsColumn(meta, catalog, schema, safeTable.toUpperCase(), safeCol.toUpperCase());
        } catch (SQLException e) {
            return false;
        }
    }

    /**
     * 校验并探测 {@code safe_sql} 的输出列元数据。
     *
     * @param sql       只读 SELECT SQL
     * @param sqlParams SQL 动态参数定义（用于绑定默认值）
     * @return 列元数据列表
     */
    public List<ColumnMetaVO> inspectSqlColumns(String sql, List<DatasetSpec.SqlParamDef> sqlParams) {
        String safeSql = BiSqlGuard.validateSafeSql(sql);
        MapSqlParameterSource params = buildSqlParamDefaults(sqlParams);
        String inspectSql = "SELECT * FROM (" + safeSql + ") _bi_inspect WHERE 1=0";
        return jdbcTemplate.query(inspectSql, params, rs -> {
            ResultSetMetaData md = rs.getMetaData();
            int count = md.getColumnCount();
            List<ColumnMetaVO> cols = new ArrayList<>(count);
            for (int i = 1; i <= count; i++) {
                String label = md.getColumnLabel(i);
                String colName = (label != null && !label.isBlank() ? label : md.getColumnName(i)).toLowerCase();
                int jdbcType = md.getColumnType(i);
                String typeName = md.getColumnTypeName(i);
                boolean nullable = md.isNullable(i) != ResultSetMetaData.columnNoNulls;
                cols.add(new ColumnMetaVO(
                        colName,
                        typeName,
                        nullable,
                        colName,
                        suggestRole(colName, jdbcType, typeName)
                ));
            }
            return cols;
        });
    }

    /**
     * 根据 SQL 参数定义构建默认值参数源。
     */
    public MapSqlParameterSource buildSqlParamDefaults(List<DatasetSpec.SqlParamDef> sqlParams) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        if (sqlParams == null) {
            return params;
        }
        for (DatasetSpec.SqlParamDef p : sqlParams) {
            if (p.getName() == null || p.getName().isBlank()) {
                continue;
            }
            String name = BiSqlGuard.requireIdentifier(p.getName());
            params.addValue(name, coerceParamValue(p.getType(), p.getDefaultValue()));
        }
        return params;
    }

    /**
     * 按参数声明类型转换参数值。
     */
    public Object coerceParamValue(String paramType, Object rawValue) {
        if (rawValue == null) {
            return null;
        }
        String text = String.valueOf(rawValue).trim();
        if (text.isEmpty()) {
            return null;
        }
        if ("NUMBER".equalsIgnoreCase(paramType)) {
            return new BigDecimal(text);
        }
        if ("DATE".equalsIgnoreCase(paramType) && text.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
            return LocalDate.parse(text);
        }
        return text;
    }

    private void readColumns(
            DatabaseMetaData meta,
            String catalog,
            String schema,
            String tablePattern,
            List<ColumnMetaVO> sink
    ) throws SQLException {
        try (ResultSet rs = meta.getColumns(catalog, schema, tablePattern, "%")) {
            while (rs.next()) {
                String colName = rs.getString("COLUMN_NAME");
                if (colName == null) {
                    continue;
                }
                String lowerName = colName.toLowerCase();
                int dataType = rs.getInt("DATA_TYPE");
                String typeName = rs.getString("TYPE_NAME");
                int nullableInt = rs.getInt("NULLABLE");
                String remarks = rs.getString("REMARKS");
                sink.add(new ColumnMetaVO(
                        lowerName,
                        typeName != null ? typeName : "VARCHAR",
                        nullableInt != DatabaseMetaData.columnNoNulls,
                        remarks != null ? remarks : "",
                        suggestRole(lowerName, dataType, typeName)
                ));
            }
        }
    }

    private boolean existsColumn(
            DatabaseMetaData meta,
            String catalog,
            String schema,
            String tablePattern,
            String columnPattern
    ) throws SQLException {
        try (ResultSet rs = meta.getColumns(catalog, schema, tablePattern, columnPattern)) {
            return rs.next();
        }
    }

    private String suggestRole(String columnName, int jdbcType, String typeName) {
        if (jdbcType == Types.DATE || jdbcType == Types.TIMESTAMP || jdbcType == Types.TIMESTAMP_WITH_TIMEZONE
                || columnName.endsWith("_date") || columnName.endsWith("_at") || columnName.endsWith("_time")) {
            return "DATE";
        }
        boolean numeric = jdbcType == Types.DECIMAL || jdbcType == Types.NUMERIC
                || jdbcType == Types.INTEGER || jdbcType == Types.BIGINT
                || jdbcType == Types.DOUBLE || jdbcType == Types.FLOAT
                || jdbcType == Types.SMALLINT || jdbcType == Types.TINYINT
                || (typeName != null && typeName.toUpperCase().contains("DECIMAL"));
        if (numeric && !AUDIT_SKIP_COLUMNS.contains(columnName) && !columnName.endsWith("_id")) {
            return "METRIC";
        }
        if (AUDIT_SKIP_COLUMNS.contains(columnName)) {
            return "SYSTEM";
        }
        return "DIMENSION";
    }

    /** 业务表/视图元数据视图对象 */
    public record TableMetaVO(String tableName, String tableType, String remarks) {
    }

    /** 表列元数据视图对象 */
    public record ColumnMetaVO(String columnName, String dataType, boolean nullable, String remarks, String suggestedRole) {
    }
}
