package io.vibeboot.core.bi.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 声明式 BI 看板与报表定义模型，对应 {@code *.dashboard.json} 与 {@code schemas/dashboard.schema.json}。
 */
@Getter
@Setter
public class DashboardSpec {

    /** JSON Schema 引用路径（仅用于编辑器提示） */
    @JsonProperty("$schema")
    private String schemaRef;

    /** 看板唯一编码 */
    private String code;

    /** 看板显示标题 */
    private String title;

    /** 访问该看板所需的权限码 */
    private String permission;

    /** 菜单注册配置 */
    private MenuConfig menu = new MenuConfig();

    /** 顶部全局筛选器配置 */
    private List<GlobalFilterDef> globalFilters = new ArrayList<>();

    /** 看板组件列表 */
    private List<WidgetSpec> widgets = new ArrayList<>();

    /** 看板菜单注册属性 */
    @Getter
    @Setter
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
    public static class GlobalFilterDef {
        /** 对应数据集中的筛选字段名 */
        private String field;
        /** 显示名称 */
        private String label;
        /** 筛选类型（text / select / date_range） */
        private String type;
        /** 关联数据字典编码 */
        private String dictType;
        /** 默认日期快捷预设 */
        private String defaultPreset;
    }

    /** 看板组件网格尺寸 */
    @Getter
    @Setter
    public static class GridConfig {
        /** 12 栅格占用列数（1~12） */
        private int colSpan = 12;
    }

    /** 单个可视化组件或报表定义 */
    @Getter
    @Setter
    public static class WidgetSpec {
        /** 组件唯一标识 */
        private String id;
        /** 组件类型（kpi / line / bar / pie / table） */
        private String type;
        /** 组件标题 */
        private String title;
        /** 栅格布局配置 */
        private GridConfig grid = new GridConfig();
        /** 绑定的数据集编码 */
        private String dataset;
        /** 单指标编码（kpi / pie 使用） */
        private String metric;
        /** 单维度编码（pie 使用） */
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
    }
}
