package io.vibeboot.core.bi.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 低代码 BI 数据集定义模型，统一承载数据来源、维度、基础与衍生指标、筛选器及 SQL 动态参数配置。
 */
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class DatasetSpec {

    /** 数据集唯一编码 */
    private String code;

    /** 数据集名称 */
    private String name;

    /** 数据集业务说明 */
    private String description;

    /** 查询该数据集所需的权限码 */
    private String permission = "bi:dataset:query";

    /** 主日期字段编码（用于自动推算同比/环比区间） */
    private String primaryDateField;

    /** 行级数据权限配置 */
    private DataScopeConfig dataScope = new DataScopeConfig();

    /** 数据源配置 */
    private SourceConfig source = new SourceConfig();

    /** SQL 动态参数定义列表（safe_sql 模式下绑定预编译占位符） */
    private List<SqlParamDef> sqlParams = new ArrayList<>();

    /** 维度字段列表 */
    private List<DimensionDef> dimensions = new ArrayList<>();

    /** 指标聚合与衍生计算字段列表 */
    private List<MetricDef> metrics = new ArrayList<>();

    /** 支持的筛选器列表 */
    private List<FilterDef> filters = new ArrayList<>();

    /** 数据权限隔离列配置 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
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
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SourceConfig {
        /** 来源类型（table 或 safe_sql） */
        private String type = "table";
        /** 物理表名或视图名（type=table 时必填） */
        private String table;
        /** 只读 SQL 查询（type=safe_sql 时必填） */
        private String sql;
    }

    /** safe_sql 动态参数定义 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SqlParamDef {
        /** 参数名（对应 SQL 中的 :name 占位符） */
        private String name;
        /** 参数中文标签 */
        private String label;
        /** 参数数据类型（STRING / NUMBER / DATE） */
        private String type = "STRING";
        /** 参数默认值 */
        private String defaultValue;
    }

    /** 分析维度定义 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DimensionDef {
        /** 维度逻辑字段名 */
        private String field;
        /** 物理列名（默认同 field） */
        private String column;
        /** 自定义跨库 SQL 表达式（如月份截取，优先级低于标准日期粒度配置） */
        private String expr;
        /** 中文展示名称 */
        private String label;
        /** 日期截断粒度（NONE / DAY / WEEK / MONTH / YEAR） */
        private String dateGranularity = "NONE";
        /** 关联数据字典编码（用于将枚举编码翻译为中文标签） */
        private String dictType;
        /** 是否为主日期字段 */
        private Boolean primaryDate = false;
    }

    /** 条件聚合过滤规则 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class MetricCondition {
        /** 条件过滤列名 */
        private String column;
        /** 比较操作符（EQ / NE / GT / GTE / LT / LTE / IN） */
        private String operator = "EQ";
        /** 比较值（IN 操作符可用逗号分隔多个值） */
        private String value;
    }

    /** 聚合指标与衍生计算指标定义 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class MetricDef {
        /** 指标逻辑字段名 */
        private String field;
        /** 指标类别（BASE 基础聚合指标 / DERIVED 衍生四则计算指标） */
        private String kind = "BASE";
        /** 聚合方式（SUM / COUNT / COUNT_DISTINCT / AVG / MIN / MAX，kind=BASE 时使用） */
        private String agg = "SUM";
        /** 物理列名（kind=BASE 时使用） */
        private String column;
        /** 条件聚合过滤规则列表（kind=BASE 时可选，通过 CASE WHEN 安全注入） */
        private List<MetricCondition> conditions = new ArrayList<>();
        /** 衍生计算公式（kind=DERIVED 时使用，如 ${paid_amount} / ${total_amount}） */
        private String expression;
        /** 中文展示名称 */
        private String label;
        /** 展示格式（number / currency_cny / percent / integer） */
        private String format = "number";
    }

    /** 筛选条件定义 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FilterDef {
        /** 筛选字段名 */
        private String field;
        /** 物理列名（默认同 field） */
        private String column;
        /** 中文标签 */
        private String label;
        /** 筛选控件类型（text / select / date_range / number_range） */
        private String type = "text";
        /** 关联数据字典编码 */
        private String dictType;
        /** 默认筛选值 */
        private String defaultValue;
    }
}
