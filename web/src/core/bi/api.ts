/**
 * 声明式 BI 看板与报表前端 API 接口封装。
 */
import { http } from '../api/http'

/** 看板顶部全局筛选器定义 */
export interface GlobalFilterDef {
  field: string
  label: string
  type: 'text' | 'select' | 'date_range'
  dictType?: string
  defaultPreset?: string
}

/** 看板单个组件定义 */
export interface WidgetSpec {
  id: string
  type: 'kpi' | 'line' | 'bar' | 'pie' | 'table'
  title: string
  grid: { colSpan: number }
  dataset: string
  metric?: string
  dimension?: string
  xAxis?: string
  series?: string[]
  columns?: string[]
  exportable?: boolean
}

/** 看板完整定义 */
export interface DashboardSpec {
  code: string
  title: string
  permission: string
  globalFilters?: GlobalFilterDef[]
  widgets: WidgetSpec[]
}

/** 看板详情接口返回值 */
export interface DashboardDetailVO {
  dashboard: DashboardSpec
  datasetFieldLabels: Record<string, Record<string, string>>
}

/** KPI 单值卡片查询结果 */
export interface KpiResult {
  label: string
  value: number | string
  format: string
}

/** 折线图/柱状图序列 */
export interface ChartSeries {
  field: string
  label: string
  format: string
  data: Array<number | string>
}

/** 折线图/柱状图查询结果 */
export interface ChartResult {
  categories: string[]
  series: ChartSeries[]
}

/** 饼图单项 */
export interface PieItem {
  name: string
  value: number | string
}

/** 饼图查询结果 */
export interface PieResult {
  metricLabel: string
  format: string
  items: PieItem[]
}

/** 表格列元数据 */
export interface ColumnMeta {
  field: string
  label: string
  kind: string
  format: string
}

/** 表格查询结果 */
export interface TableResult {
  columns: ColumnMeta[]
  rows: Record<string, unknown>[]
}

/** 配置校验结果 */
export interface ValidationResult {
  valid: boolean
  errors: string[]
  code?: string
  title?: string
}

/** 看板摘要 */
export interface DashboardSummary {
  code: string
  title: string
  permission: string
}

/** 声明式 BI 接口集合 */
export const biApi = {
  /** 查询当前用户可访问的看板列表 */
  listDashboards() {
    return http.get<never, DashboardSummary[]>('/api/bi/dashboards')
  },
  /** 获取看板详细定义与字段标签 */
  getDashboard(code: string) {
    return http.get<never, DashboardDetailVO>(`/api/bi/dashboards/${code}`)
  },
  /** 查询看板内单个组件数据 */
  queryWidget<T = unknown>(dashboardCode: string, widgetId: string, filters: Record<string, unknown>) {
    return http.post<never, T>(`/api/bi/query/${dashboardCode}/${widgetId}`, filters)
  },
  /** 导出表格组件数据为 Excel 文件并触发浏览器下载 */
  async exportWidget(
    dashboardCode: string,
    widgetId: string,
    filters: Record<string, unknown>,
    fileName?: string
  ) {
    const blob = await http.post<never, Blob>(`/api/bi/export/${dashboardCode}/${widgetId}`, filters, {
      responseType: 'blob'
    })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `${fileName || widgetId}.xlsx`
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    URL.revokeObjectURL(url)
  },
  /** 在线校验看板 JSON 或数据集 YAML 配置 */
  validateConfig(type: 'dashboard' | 'dataset', content: string) {
    return http.post<never, ValidationResult>('/api/bi/validate', { type, content })
  }
}
