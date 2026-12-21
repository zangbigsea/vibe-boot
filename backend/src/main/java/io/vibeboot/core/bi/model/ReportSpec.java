package io.vibeboot.core.bi.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 低代码 BI 独立报表定义模型，支持明细表、分组汇总表与二维交叉透视表（Pivot），
 * 包含多级表头、同环比列、条件高亮、默认排序及底部合计配置。
 */
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class ReportSpec {

    /** 报表唯一编码 */
    private String code;

    /** 报表标题 */
    private String title;

    /** 报表业务说明 */
    private String description;

    /** 报表类型（DETAIL 明细表 / SUMMARY 分组汇总表 / PIVOT 交叉透视表） */
    private String reportType = "SUMMARY";

    /** 关联数据集编码 */
    private String datasetCode;

    /** 明细与汇总模式展示列配置 */
    private List<ReportColumnDef> columns = new ArrayList<>();

    /** 交叉透视表配置（reportType=PIVOT 时使用） */
    private PivotConfig pivotConfig = new PivotConfig();

    /** 顶部筛选器配置 */
    private List<DashboardSpec.GlobalFilterDef> filters = new ArrayList<>();

    /** 默认排序规则 */
    private SortConfig defaultSort = new SortConfig();

    /** 是否开启底部合计行 */
    private boolean summaryEnabled = true;

    /** 默认分页大小（遵循全系统统一默认 10 条） */
    private int pageSize = 10;

    /** 报表列配置 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ReportColumnDef {
        /** 对应数据集中的维度、指标或明细物理列名 */
        private String field;
        /** 列显示标题 */
        private String label;
        /** 所属多级表头父分组名称（可选） */
        private String groupTitle;
        /** 对齐方式（left / center / right） */
        private String align = "left";
        /** 固定列宽（px，可选） */
        private Integer width;
        /** 冻结方向（left / right，可选） */
        private String fixed;
        /** 展示格式（text / number / currency_cny / integer / percent / date / datetime） */
        private String format = "text";
        /** 关联数据字典编码（可选，用于展示中文标签） */
        private String dictType;
        /** 是否支持点击表头排序 */
        private Boolean sortable = false;
        /** 同环比对比类型（NONE / YOY / MOM / PREV_PERIOD，汇总指标列可选） */
        private String compareType = "NONE";
        /** 单元格条件高亮规则列表 */
        private List<HighlightRule> highlightRules = new ArrayList<>();
    }

    /** 单元格条件高亮规则 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class HighlightRule {
        /** 比较操作符（GT / GTE / LT / LTE / EQ / NE） */
        private String operator = "GT";
        /** 阈值（数值或字符串） */
        private String threshold;
        /** 文字颜色（如 #dc2626） */
        private String textColor;
        /** 背景色（如 #fef2f2） */
        private String bgColor;
    }

    /** 交叉透视表配置 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PivotConfig {
        /** 行维度字段编码列表 */
        private List<String> rowDimensions = new ArrayList<>();
        /** 列维度字段编码（交叉展开列） */
        private String columnDimension;
        /** 交叉聚合指标字段编码列表 */
        private List<String> metrics = new ArrayList<>();
        /** 是否显示行合计列 */
        private boolean showRowTotal = true;
        /** 是否显示列合计行 */
        private boolean showColTotal = true;
        /** 列维度分桶数量上限（默认 24，最大 60） */
        private int maxColumnBuckets = 24;
    }

    /** 默认排序配置 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SortConfig {
        /** 排序字段编码 */
        private String field;
        /** 排序方向（ASC / DESC） */
        private String direction = "ASC";
    }
}
