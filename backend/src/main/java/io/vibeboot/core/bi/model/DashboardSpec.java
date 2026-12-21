package io.vibeboot.core.bi.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 低代码 BI 看板定义模型，承载全局筛选器、自动刷新间隔及 12 栅格多类型组件编排配置
 * （支持 KPI、柱状/堆叠/条形、折线/面积、饼图/环形、漏斗、仪表盘、内嵌表格、嵌入式报表、文本卡与多 Tab 容器）。
 */
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class DashboardSpec {

    /** 看板唯一编码 */
    private String code;

    /** 看板显示标题 */
    private String title;

    /** 看板业务说明 */
    private String description;

    /** 访问该看板所需的权限码 */
    private String permission;

    /** 看板主题模式（LIGHT 浅色标准 / DARK 深色大屏） */
    private String theme = "LIGHT";

    /** 自动刷新间隔秒数（0 表示不自动刷新） */
    private Integer refreshIntervalSeconds = 0;

    /** 菜单注册配置 */
    private MenuConfig menu = new MenuConfig();

    /** 顶部全局筛选器配置 */
    private List<GlobalFilterDef> globalFilters = new ArrayList<>();

    /** 看板组件列表 */
    private List<WidgetSpec> widgets = new ArrayList<>();

    /**
     * 递归提取顶层与多 Tab 容器内需要绑定数据集查询的全部组件。
     *
     * @return 数据类组件列表
     */
    public List<WidgetSpec> flattenDataWidgets() {
        List<WidgetSpec> result = new ArrayList<>();
        collectDataWidgets(this.widgets, result);
        return result;
    }

    /**
     * 递归查找指定 ID 的组件（支持检索 {@code tabs} 容器内部子组件）。
     *
     * @param widgetId 组件 ID
     * @return 匹配的组件定义，未找到返回 null
     */
    public WidgetSpec findWidgetById(String widgetId) {
        if (widgetId == null) {
            return null;
        }
        return searchWidget(this.widgets, widgetId);
    }

    private void collectDataWidgets(List<WidgetSpec> list, List<WidgetSpec> sink) {
        if (list == null) {
            return;
        }
        for (WidgetSpec w : list) {
            if ("tabs".equalsIgnoreCase(w.getType())) {
                if (w.getTabs() != null) {
                    for (TabPaneSpec pane : w.getTabs()) {
                        collectDataWidgets(pane.getWidgets(), sink);
                    }
                }
            } else if (!"text".equalsIgnoreCase(w.getType()) && !"report".equalsIgnoreCase(w.getType())) {
                sink.add(w);
            }
        }
    }

    private WidgetSpec searchWidget(List<WidgetSpec> list, String widgetId) {
        if (list == null) {
            return null;
        }
        for (WidgetSpec w : list) {
            if (widgetId.equals(w.getId())) {
                return w;
            }
            if ("tabs".equalsIgnoreCase(w.getType()) && w.getTabs() != null) {
                for (TabPaneSpec pane : w.getTabs()) {
                    WidgetSpec found = searchWidget(pane.getWidgets(), widgetId);
                    if (found != null) {
                        return found;
                    }
                }
            }
        }
        return null;
    }

    /** 看板菜单注册属性 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class MenuConfig {
        /** 父级菜单编码 */
        private String parent = "bi";
        /** Element Plus 图标名 */
        private String icon = "DataAnalysis";
        /** 排序号 */
        private Integer order = 10;
    }

    /** 顶部全局筛选器定义 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GlobalFilterDef {
        /** 对应数据集中的筛选字段名 */
        private String field;
        /** 显示名称 */
        private String label;
        /** 筛选类型（text / select / date_range / number_range） */
        private String type;
        /** 关联数据字典编码 */
        private String dictType;
        /** 默认日期快捷预设 */
        private String defaultPreset;
    }

    /** 看板组件网格尺寸 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GridConfig {
        /** 12 栅格占用列数（1~12） */
        private int colSpan = 12;
        /** 卡片高度（px，可选） */
        private Integer height;
    }

    /** 图表样式增强配置 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ChartStyleConfig {
        /** 柱状图是否堆叠展示 */
        private Boolean stacked = false;
        /** 柱状图是否横向条形展示 */
        private Boolean horizontal = false;
        /** 折线图是否填充面积 */
        private Boolean area = false;
        /** 折线图是否启用平滑曲线 */
        private Boolean smooth = true;
        /** 饼图是否展示为环形图 */
        private Boolean donut = true;
    }

    /** 图表下钻至明细报表配置 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DrillDownConfig {
        /** 是否启用点击下钻 */
        private Boolean enabled = false;
        /** 下钻目标已发布报表编码 */
        private String reportCode;
        /** 点击类别值映射到目标报表的筛选字段名 */
        private String targetField;
    }

    /** 多 Tab 容器页签定义 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TabPaneSpec {
        /** 页签唯一标识 */
        private String id;
        /** 页签显示名称 */
        private String label;
        /** 页签内嵌套的子组件列表 */
        private List<WidgetSpec> widgets = new ArrayList<>();
    }

    /** 单个可视化组件、嵌入报表或容器定义 */
    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class WidgetSpec {
        /** 组件唯一标识 */
        private String id;
        /** 组件类型（kpi / bar / line / pie / funnel / gauge / table / report / text / tabs） */
        private String type;
        /** 组件标题 */
        private String title;
        /** 栅格布局配置 */
        private GridConfig grid = new GridConfig();
        /** 绑定的数据集编码 */
        private String dataset;
        /** 单指标编码（kpi / pie / funnel / gauge 使用） */
        private String metric;
        /** 副指标编码（kpi 卡片可选，展示对比辅助信息） */
        private String subMetric;
        /** 仪表盘目标值（gauge 使用） */
        private BigDecimal targetValue;
        /** 同环比对比类型（NONE / YOY / MOM / PREV_PERIOD，kpi 组件可选） */
        private String compareType = "NONE";
        /** 单维度编码（pie / funnel 使用） */
        private String dimension;
        /** X 轴维度编码（line / bar 使用） */
        @JsonProperty("xAxis")
        private String xAxis;
        /** 多序列指标编码列表（line / bar 使用） */
        private List<String> series = new ArrayList<>();
        /** 表格展示列编码列表（table 使用，支持维度与指标混排） */
        private List<String> columns = new ArrayList<>();
        /** 是否开启 Excel 导出按钮 */
        private boolean exportable = false;
        /** 图表样式配置 */
        private ChartStyleConfig chartStyle = new ChartStyleConfig();
        /** 嵌入式报表编码（report 类型使用） */
        private String reportCode;
        /** 文本卡片纯文本内容（text 类型使用） */
        private String textContent;
        /** 文本卡片对齐方式（left / center / right） */
        private String textAlign = "left";
        /** 文本卡片强调色（可选） */
        private String accentColor;
        /** 多 Tab 页签列表（tabs 类型使用） */
        private List<TabPaneSpec> tabs = new ArrayList<>();
        /** 是否允许图表点击参与跨组件联动过滤 */
        private Boolean crossFilterEnabled = true;
        /** 图表点击下钻报表配置 */
        private DrillDownConfig drillDown = new DrillDownConfig();
    }
}
