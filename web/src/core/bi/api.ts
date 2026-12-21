/**
 * 低代码 BI 平台前端 API 接口与类型定义模块（数据集、独立报表、发布回滚、运行查询、Excel/CSV 导出与看板）。
 */
import { http, type PageResult } from '../api/http'

/** 看板/报表顶部全局筛选器定义 */
export interface GlobalFilterDef {
  field: string
  label: string
  type: 'text' | 'select' | 'date_range' | 'number_range'
  dictType?: string
  defaultPreset?: string
}

/** 图表样式增强配置 */
export interface ChartStyleConfig {
  stacked?: boolean
  horizontal?: boolean
  area?: boolean
  smooth?: boolean
  donut?: boolean
}

/** 图表点击下钻报表配置 */
export interface DrillDownConfig {
  enabled?: boolean
  reportCode?: string
  targetField?: string
}

/** 多 Tab 容器页签定义 */
export interface TabPaneSpec {
  id: string
  label: string
  widgets: WidgetSpec[]
}

/** 看板支持的全量组件类型 */
export type DashboardWidgetType =
  | 'kpi'
  | 'bar'
  | 'line'
  | 'pie'
  | 'funnel'
  | 'gauge'
  | 'table'
  | 'report'
  | 'text'
  | 'tabs'

/** 看板单个组件定义 */
export interface WidgetSpec {
  id: string
  type: DashboardWidgetType
  title: string
  grid: { colSpan: number; height?: number }
  dataset?: string
  metric?: string
  subMetric?: string
  targetValue?: number
  compareType?: 'NONE' | 'YOY' | 'MOM' | 'PREV_PERIOD'
  dimension?: string
  xAxis?: string
  series?: string[]
  columns?: string[]
  exportable?: boolean
  chartStyle?: ChartStyleConfig
  reportCode?: string
  textContent?: string
  textAlign?: 'left' | 'center' | 'right'
  accentColor?: string
  tabs?: TabPaneSpec[]
  crossFilterEnabled?: boolean
  drillDown?: DrillDownConfig
}

/** 看板完整定义 */
export interface DashboardSpec {
  code: string
  title: string
  description?: string
  permission: string
  theme?: 'LIGHT' | 'DARK'
  refreshIntervalSeconds?: number
  globalFilters?: GlobalFilterDef[]
  widgets: WidgetSpec[]
}

/** 看板详情接口返回值 */
export interface DashboardDetailVO {
  dashboard: DashboardSpec
  datasetFieldLabels: Record<string, Record<string, string>>
}

/** KPI 单值卡片与仪表盘查询结果 */
export interface KpiResult {
  label: string
  value: number | string
  format: string
  compareType?: string | null
  previousValue?: number | string | null
  delta?: number | string | null
  growthRate?: number | null
  subLabel?: string | null
  subValue?: number | string | null
  subFormat?: string | null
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
  rawCategories?: string[]
  series: ChartSeries[]
}

/** 饼图单项 */
export interface PieItem {
  name: string
  rawName?: string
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
  dictType?: string | null
}

/** 表格查询结果 */
export interface TableResult {
  columns: ColumnMeta[]
  rows: Record<string, unknown>[]
  dictLabels?: Record<string, Record<string, string>>
}

/** 看板摘要 */
export interface DashboardSummary {
  code: string
  title: string
  permission: string
}

/** 看板管理清单项 */
export interface DashboardManageVO {
  id: number
  code: string
  title: string
  description?: string
  permission: string
  theme: string
  status: string
  currentVersion: number
  mountMenu: boolean
  publishedAt?: string
  updatedAt: string
}

/** safe_sql 动态参数定义 */
export interface SqlParamDef {
  name: string
  label: string
  type: 'STRING' | 'NUMBER' | 'DATE'
  defaultValue?: string
}

/** 数据集维度定义 */
export interface DimensionDef {
  field: string
  column?: string
  expr?: string
  label: string
  dateGranularity?: 'NONE' | 'DAY' | 'WEEK' | 'MONTH' | 'YEAR'
  dictType?: string
  primaryDate?: boolean
}

/** 条件聚合过滤规则 */
export interface MetricCondition {
  column: string
  operator: 'EQ' | 'NE' | 'GT' | 'GTE' | 'LT' | 'LTE' | 'IN'
  value: string
}

/** 数据集指标定义（基础聚合 / 衍生四则公式） */
export interface MetricDef {
  field: string
  kind: 'BASE' | 'DERIVED'
  agg?: 'SUM' | 'COUNT' | 'COUNT_DISTINCT' | 'AVG' | 'MIN' | 'MAX'
  column?: string
  conditions?: MetricCondition[]
  expression?: string
  label: string
  format: 'number' | 'currency_cny' | 'percent' | 'integer'
}

/** 数据集筛选器定义 */
export interface FilterDef {
  field: string
  column?: string
  label: string
  type: 'text' | 'select' | 'date_range' | 'number_range'
  dictType?: string
  defaultValue?: string
}

/** 数据集下拉选项（含完整维度/指标/筛选器元数据） */
export interface DatasetOptionVO {
  id: number
  code: string
  name: string
  permission: string
  primaryDateField?: string
  dimensions: DimensionDef[]
  metrics: MetricDef[]
  filters: FilterDef[]
}

/** 数据集分页列表摘要 */
export interface BiDatasetSummary {
  id: number
  code: string
  name: string
  description?: string
  sourceType: 'table' | 'safe_sql'
  sourceSummary: string
  permission: string
  dataScopeEnabled: boolean
  dimensionCount: number
  metricCount: number
  status: 'ACTIVE' | 'DISABLED'
  updatedAt: string
}

/** 数据集完整详情 */
export interface BiDatasetDetail {
  id: number
  code: string
  name: string
  description?: string
  sourceType: 'table' | 'safe_sql'
  sourceTable?: string
  sourceSql?: string
  permission: string
  primaryDateField?: string
  dataScopeEnabled: boolean
  deptColumn: string
  userColumn: string
  status: 'ACTIVE' | 'DISABLED'
  sqlParams: SqlParamDef[]
  dimensions: DimensionDef[]
  metrics: MetricDef[]
  filters: FilterDef[]
  updatedAt: string
}

/** 数据集保存请求载荷 */
export interface BiDatasetSaveReq {
  code: string
  name: string
  description?: string
  sourceType: 'table' | 'safe_sql'
  sourceTable?: string
  sourceSql?: string
  permission: string
  primaryDateField?: string
  dataScopeEnabled: boolean
  deptColumn: string
  userColumn: string
  status: 'ACTIVE' | 'DISABLED'
  sqlParams: SqlParamDef[]
  dimensions: DimensionDef[]
  metrics: MetricDef[]
  filters: FilterDef[]
}

/** 数据库业务表元数据 */
export interface TableMetaVO {
  tableName: string
  tableType: string
  remarks: string
}

/** 数据表列元数据 */
export interface ColumnMetaVO {
  columnName: string
  dataType: string
  nullable: boolean
  remarks: string
  suggestedRole: 'DATE' | 'METRIC' | 'DIMENSION' | 'SYSTEM'
}

/** 数据集试跑预览结果 */
export interface DatasetPreviewResult {
  mode: 'RAW' | 'AGGREGATED'
  columns: ColumnMeta[]
  rows: Record<string, unknown>[]
  kpis: KpiResult[]
}

/** 报表单元格条件高亮规则 */
export interface HighlightRule {
  operator: 'GT' | 'GTE' | 'LT' | 'LTE' | 'EQ' | 'NE'
  threshold: string
  textColor?: string
  bgColor?: string
}

/** 报表列定义 */
export interface ReportColumnDef {
  field: string
  label: string
  groupTitle?: string
  align: 'left' | 'center' | 'right'
  width?: number
  fixed?: 'left' | 'right' | ''
  format: 'text' | 'number' | 'currency_cny' | 'integer' | 'percent' | 'date' | 'datetime'
  dictType?: string
  sortable?: boolean
  compareType?: 'NONE' | 'YOY' | 'MOM' | 'PREV_PERIOD'
  highlightRules?: HighlightRule[]
}

/** 交叉透视表配置 */
export interface PivotConfig {
  rowDimensions: string[]
  columnDimension: string
  metrics: string[]
  showRowTotal: boolean
  showColTotal: boolean
  maxColumnBuckets: number
}

/** 报表默认排序配置 */
export interface ReportSortConfig {
  field?: string
  direction: 'ASC' | 'DESC'
}

/** 已发布报表运行时元数据 */
export interface ReportSpec {
  code: string
  title: string
  description?: string
  reportType: 'DETAIL' | 'SUMMARY' | 'PIVOT'
  datasetCode: string
  columns: ReportColumnDef[]
  pivotConfig: PivotConfig
  filters: GlobalFilterDef[]
  defaultSort?: ReportSortConfig
  summaryEnabled: boolean
  pageSize: number
}

/** 报表管理分页列表项 */
export interface ReportSummaryVO {
  id: number
  code: string
  title: string
  description?: string
  datasetCode: string
  reportType: 'DETAIL' | 'SUMMARY' | 'PIVOT'
  permission: string
  status: 'DRAFT' | 'PUBLISHED' | 'OFFLINE'
  currentVersion: number
  mountMenu: boolean
  publishedAt?: string
  updatedAt: string
}

/** 报表详情 */
export interface ReportDetailVO {
  id: number
  code: string
  title: string
  description?: string
  datasetCode: string
  reportType: 'DETAIL' | 'SUMMARY' | 'PIVOT'
  permission: string
  status: 'DRAFT' | 'PUBLISHED' | 'OFFLINE'
  currentVersion: number
  mountMenu: boolean
  menuIcon: string
  menuOrder: number
  columns: ReportColumnDef[]
  pivotConfig: PivotConfig
  filters: GlobalFilterDef[]
  defaultSort: ReportSortConfig
  summaryEnabled: boolean
  pageSize: number
  authorizedRoleIds: number[]
  publishedAt?: string
  updatedAt: string
}

/** 报表保存请求 */
export interface ReportSaveReq {
  code: string
  title: string
  description?: string
  datasetCode: string
  reportType: 'DETAIL' | 'SUMMARY' | 'PIVOT'
  permission: string
  mountMenu: boolean
  menuIcon: string
  menuOrder: number
  columns: ReportColumnDef[]
  pivotConfig: PivotConfig
  filters: GlobalFilterDef[]
  defaultSort: ReportSortConfig
  summaryEnabled: boolean
  pageSize: number
}

/** 报表运行时查询列元数据 */
export interface ReportColumnMeta {
  field: string
  label: string
  groupTitle?: string | null
  align: 'left' | 'center' | 'right'
  width?: number | null
  fixed?: 'left' | 'right' | null
  kind: 'dimension' | 'metric'
  format: string
  dictType?: string | null
  sortable: boolean
  highlightRules?: HighlightRule[]
}

/** 报表查询结果 */
export interface ReportQueryResult {
  reportType: 'DETAIL' | 'SUMMARY' | 'PIVOT'
  columns: ReportColumnMeta[]
  rows: Record<string, unknown>[]
  summaryRow?: Record<string, unknown> | null
  total: number
  page: number
  size: number
  dictLabels: Record<string, Record<string, string>>
}

/** 发布版本快照 */
export interface PublishVersionVO {
  id: number
  versionNo: number
  title: string
  remark?: string
  publishedByName?: string
  publishedAt: string
  configJson: string
}

/** 可授权角色选项 */
export interface RoleOptionVO {
  id: number
  code: string
  name: string
  dataScope: string
}

/** 看板管理完整编辑详情 */
export interface DashboardDetailManageVO {
  id: number
  code: string
  title: string
  description?: string
  permission: string
  theme: 'LIGHT' | 'DARK'
  refreshIntervalSeconds: number
  status: 'DRAFT' | 'PUBLISHED' | 'OFFLINE'
  currentVersion: number
  mountMenu: boolean
  menuIcon: string
  menuOrder: number
  globalFilters: GlobalFilterDef[]
  widgets: WidgetSpec[]
  authorizedRoleIds: number[]
  publishedAt?: string
  updatedAt: string
}

/** 看板新增/保存草稿请求 */
export interface DashboardSaveReq {
  code: string
  title: string
  description?: string
  permission: string
  theme: 'LIGHT' | 'DARK'
  refreshIntervalSeconds: number
  mountMenu: boolean
  menuIcon: string
  menuOrder: number
  globalFilters: GlobalFilterDef[]
  widgets: WidgetSpec[]
}

/** 已发布报表下拉选项 */
export interface PublishedReportOptionVO {
  code: string
  title: string
  datasetCode: string
  reportType: string
}

/** 低代码 BI 前端 API 集合 */
export const biApi = {
  /** 查询当前用户可访问的已发布看板列表 */
  listDashboards() {
    return http.get<never, DashboardSummary[]>('/api/bi/dashboards')
  },
  /** 查询后台看板管理清单 */
  listManageDashboards() {
    return http.get<never, DashboardManageVO[]>('/api/bi/dashboards/manage-list')
  },
  /** 获取已发布看板详细定义与字段标签 */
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
    triggerBlobDownload(blob, `${fileName || widgetId}.xlsx`)
  },

  /** 分页查询数据集列表 */
  listDatasets(params: { page: number; size: number; keyword?: string; sourceType?: string; status?: string }) {
    return http.get<never, PageResult<BiDatasetSummary>>('/api/bi/datasets', { params })
  },
  /** 查询全部启用数据集选项 */
  listDatasetOptions() {
    return http.get<never, DatasetOptionVO[]>('/api/bi/datasets/options')
  },
  /** 查询数据集完整详情 */
  getDataset(id: number) {
    return http.get<never, BiDatasetDetail>(`/api/bi/datasets/${id}`)
  },
  /** 新增数据集 */
  createDataset(data: BiDatasetSaveReq) {
    return http.post<never, BiDatasetDetail>('/api/bi/datasets', data)
  },
  /** 更新数据集 */
  updateDataset(id: number, data: BiDatasetSaveReq) {
    return http.put<never, BiDatasetDetail>(`/api/bi/datasets/${id}`, data)
  },
  /** 删除数据集 */
  deleteDataset(id: number) {
    return http.delete<never, void>(`/api/bi/datasets/${id}`)
  },
  /** 探测当前系统主库业务表与视图 */
  listMetaTables() {
    return http.get<never, TableMetaVO[]>('/api/bi/datasets/meta/tables')
  },
  /** 探测指定业务表或视图列信息 */
  listMetaTableColumns(tableName: string) {
    return http.get<never, ColumnMetaVO[]>(`/api/bi/datasets/meta/tables/${tableName}/columns`)
  },
  /** 校验并探测 safe_sql 输出字段 */
  inspectSqlColumns(sql: string, sqlParams: SqlParamDef[]) {
    return http.post<never, ColumnMetaVO[]>('/api/bi/datasets/meta/inspect-sql', { sql, sqlParams })
  },
  /** 在线试跑数据集配置预览 */
  previewDataset(payload: {
    dataset: BiDatasetSaveReq
    mode: 'RAW' | 'AGGREGATED'
    compareType?: 'NONE' | 'YOY' | 'MOM' | 'PREV_PERIOD'
    filters: Record<string, unknown>
  }) {
    return http.post<never, DatasetPreviewResult>('/api/bi/datasets/preview', payload)
  },

  /** 分页查询报表管理列表 */
  listReports(params: {
    page: number
    size: number
    keyword?: string
    datasetCode?: string
    reportType?: string
    status?: string
  }) {
    return http.get<never, PageResult<ReportSummaryVO>>('/api/bi/reports', { params })
  },
  /** 查询全量报表摘要清单 */
  listManageReports() {
    return http.get<never, ReportSummaryVO[]>('/api/bi/reports/list')
  },
  /** 查询可授权角色清单 */
  listReportRoles() {
    return http.get<never, RoleOptionVO[]>('/api/bi/reports/roles')
  },
  /** 获取报表详情 */
  getReport(id: number) {
    return http.get<never, ReportDetailVO>(`/api/bi/reports/${id}`)
  },
  /** 新增报表草稿 */
  createReport(data: ReportSaveReq) {
    return http.post<never, ReportDetailVO>('/api/bi/reports', data)
  },
  /** 更新报表草稿 */
  updateReport(id: number, data: ReportSaveReq) {
    return http.put<never, ReportDetailVO>(`/api/bi/reports/${id}`, data)
  },
  /** 删除报表 */
  deleteReport(id: number) {
    return http.delete<never, void>(`/api/bi/reports/${id}`)
  },
  /** 复制报表 */
  cloneReport(id: number, data: { newCode: string; newTitle?: string }) {
    return http.post<never, ReportDetailVO>(`/api/bi/reports/${id}/clone`, data)
  },
  /** 发布报表并同步菜单授权 */
  publishReport(
    id: number,
    data: {
      remark?: string
      mountMenu?: boolean
      menuIcon?: string
      menuOrder?: number
      permission?: string
      authorizedRoleIds?: number[]
    }
  ) {
    return http.post<never, ReportDetailVO>(`/api/bi/reports/${id}/publish`, data)
  },
  /** 下线报表 */
  offlineReport(id: number) {
    return http.post<never, ReportDetailVO>(`/api/bi/reports/${id}/offline`)
  },
  /** 查询报表版本历史 */
  listReportVersions(id: number) {
    return http.get<never, PublishVersionVO[]>(`/api/bi/reports/${id}/versions`)
  },
  /** 回滚报表到指定版本 */
  rollbackReport(id: number, versionNo: number) {
    return http.post<never, ReportDetailVO>(`/api/bi/reports/${id}/rollback`, { versionNo })
  },
  /** 导出报表配置 JSON */
  exportReportJson(id: number) {
    return http.get<never, string>(`/api/bi/reports/${id}/export-json`)
  },
  /** 导入 JSON 创建新报表 */
  importReportJson(data: { configJson: string; code?: string; title?: string }) {
    return http.post<never, ReportDetailVO>('/api/bi/reports/import-json', data)
  },
  /** 设计器在线试跑未保存草稿 */
  previewReport(payload: {
    report: ReportSaveReq
    page: number
    size: number
    filters: Record<string, unknown>
    sortField?: string
    sortDir?: string
  }) {
    return http.post<never, ReportQueryResult>('/api/bi/reports/preview', payload)
  },
  /** 运行时获取已发布报表元数据 */
  getRuntimeReportMeta(code: string) {
    return http.get<never, ReportSpec>(`/api/bi/reports/runtime/${code}`)
  },
  /** 运行时查询已发布报表数据 */
  queryRuntimeReport(
    code: string,
    payload: {
      page: number
      size: number
      filters: Record<string, unknown>
      sortField?: string
      sortDir?: string
    }
  ) {
    return http.post<never, ReportQueryResult>(`/api/bi/reports/runtime/${code}/query`, payload)
  },
  /** 运行时导出报表为 Excel 或 CSV 并触发下载 */
  async exportRuntimeReport(
    code: string,
    format: 'xlsx' | 'csv',
    payload: {
      page: number
      size: number
      filters: Record<string, unknown>
      sortField?: string
      sortDir?: string
    },
    fileName?: string
  ) {
    const blob = await http.post<never, Blob>(`/api/bi/reports/runtime/${code}/export?format=${format}`, payload, {
      responseType: 'blob'
    })
    triggerBlobDownload(blob, `${fileName || code}.${format}`)
  },

  /** 分页查询看板管理列表 */
  listDashboardManagePage(params: {
    page: number
    size: number
    keyword?: string
    theme?: string
    status?: string
  }) {
    return http.get<never, PageResult<DashboardManageVO>>('/api/bi/dashboards/manage', { params })
  },
  /** 查询看板发布可授权角色 */
  listDashboardRoles() {
    return http.get<never, RoleOptionVO[]>('/api/bi/dashboards/manage/roles')
  },
  /** 查询已发布报表选项（供嵌入与下钻配置） */
  listPublishedReportsForDashboard() {
    return http.get<never, PublishedReportOptionVO[]>('/api/bi/dashboards/manage/published-reports')
  },
  /** 获取看板编辑详情 */
  getDashboardManageDetail(id: number) {
    return http.get<never, DashboardDetailManageVO>(`/api/bi/dashboards/manage/${id}`)
  },
  /** 新增看板草稿 */
  createDashboard(data: DashboardSaveReq) {
    return http.post<never, DashboardDetailManageVO>('/api/bi/dashboards/manage', data)
  },
  /** 更新看板草稿 */
  updateDashboard(id: number, data: DashboardSaveReq) {
    return http.put<never, DashboardDetailManageVO>(`/api/bi/dashboards/manage/${id}`, data)
  },
  /** 删除看板 */
  deleteDashboard(id: number) {
    return http.delete<never, void>(`/api/bi/dashboards/manage/${id}`)
  },
  /** 复制看板 */
  cloneDashboard(id: number, data: { newCode: string; newTitle?: string }) {
    return http.post<never, DashboardDetailManageVO>(`/api/bi/dashboards/manage/${id}/clone`, data)
  },
  /** 发布看板并同步菜单授权 */
  publishDashboard(
    id: number,
    data: {
      remark?: string
      mountMenu?: boolean
      menuIcon?: string
      menuOrder?: number
      permission?: string
      authorizedRoleIds?: number[]
    }
  ) {
    return http.post<never, DashboardDetailManageVO>(`/api/bi/dashboards/manage/${id}/publish`, data)
  },
  /** 下线看板 */
  offlineDashboard(id: number) {
    return http.post<never, DashboardDetailManageVO>(`/api/bi/dashboards/manage/${id}/offline`)
  },
  /** 查询看板发布版本历史 */
  listDashboardVersions(id: number) {
    return http.get<never, PublishVersionVO[]>(`/api/bi/dashboards/manage/${id}/versions`)
  },
  /** 回滚看板到指定历史版本 */
  rollbackDashboard(id: number, versionNo: number) {
    return http.post<never, DashboardDetailManageVO>(`/api/bi/dashboards/manage/${id}/rollback`, { versionNo })
  },
  /** 导出看板配置 JSON */
  exportDashboardJson(id: number) {
    return http.get<never, string>(`/api/bi/dashboards/manage/${id}/export-json`)
  },
  /** 导入 JSON 创建新看板 */
  importDashboardJson(data: { configJson: string; code?: string; title?: string }) {
    return http.post<never, DashboardDetailManageVO>('/api/bi/dashboards/manage/import-json', data)
  },
  /** 画布单组件实时预览 */
  previewDashboardWidget<T = unknown>(widget: WidgetSpec, filters: Record<string, unknown> = {}) {
    return http.post<never, T>('/api/bi/dashboards/manage/preview-widget', { widget, filters })
  }
}

/** 触发浏览器文件下载 */
function triggerBlobDownload(blob: Blob, downloadName: string) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = downloadName
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}
