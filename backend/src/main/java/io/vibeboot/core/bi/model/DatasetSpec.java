package io.vibeboot.core.bi.model;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 声明式 BI 数据集定义模型，对应 {@code *.dataset.yml} 与 {@code schemas/dataset.schema.json}。
 */
@Getter
@Setter
public class DatasetSpec {

    /** 数据集唯一编码 */
    private String code;

    /** 数据集名称 */
    private String name;

    /** 查询该数据集所需的权限码 */
    private String permission;

    /** 行级数据权限配置 */
    private DataScopeConfig dataScope = new DataScopeConfig();

    /** 数据源配置 */
    private SourceConfig source = new SourceConfig();

    /** 维度字段列表 */
    private List<DimensionDef> dimensions = new ArrayList<>();

    /** 指标聚合字段列表 */
    private List<MetricDef> metrics = new ArrayList<>();

    /** 支持的筛选器列表 */
    private List<FilterDef> filters = new ArrayList<>();

    /** 数据权限隔离列配置 */
    @Getter
    @Setter
    public static class DataScopeConfig {
        /** 是否自动注入当前用户的行级数据权限 */
        private boolean enabled = true;
        /** 部门 ID 列名 */
        private String deptColumn = "dept_id";
        /** 负责人用户 ID 列名 */
        private String userColumn = "owner_id";
    }

    /** 数据源配置 */
    @Getter
    @Setter
    public static class SourceConfig {
        /** 来源类型（table 或 safe_sql） */
        private String type = "table";
        /** 物理表名（type=table 时必填） */
        private String table;
        /** 只读 SQL 查询（type=safe_sql 时必填） */
        private String sql;
    }

    /** 分析维度定义 */
    @Getter
    @Setter
    public static class DimensionDef {
        /** 维度逻辑字段名 */
        private String field;
        /** 物理列名（与 expr 二选一，默认同 field） */
        private String column;
        /** 自定义跨库 SQL 表达式（如月份截取） */
        private String expr;
        /** 中文展示名称 */
        private String label;
    }

    /** 聚合指标定义 */
    @Getter
    @Setter
    public static class MetricDef {
        /** 指标逻辑字段名 */
        private String field;
        /** 聚合方式（SUM / COUNT / AVG / MIN / MAX） */
        private String agg;
        /** 物理列名 */
        private String column;
        /** 中文展示名称 */
        private String label;
        /** 展示格式（number / currency_cny / percent / integer） */
        private String format = "number";
    }

    /** 筛选条件定义 */
    @Getter
    @Setter
    public static class FilterDef {
        /** 筛选字段名 */
        private String field;
        /** 物理列名（默认同 field） */
        private String column;
        /** 中文标签 */
        private String label;
        /** 筛选控件类型（text / select / date_range / number_range） */
        private String type;
        /** 关联数据字典编码 */
        private String dictType;
    }
}
