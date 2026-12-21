<template>
  <div
    ref="containerRef"
    v-loading="loadingMeta"
    class="dashboard-shell"
    :class="activeTheme === 'DARK' ? 'dashboard-dark' : 'dashboard-light'"
  >
    <!-- 顶部全局筛选与运行态控制栏 -->
    <div class="dashboard-toolbar page-card">
      <div class="toolbar-left">
        <template v-if="dashboard?.globalFilters?.length">
          <template v-for="f in dashboard.globalFilters" :key="f.field">
            <el-input
              v-if="f.type === 'text'"
              v-model="filterValues[f.field]"
              :placeholder="`请输入${f.label}`"
              clearable
              style="width: 180px"
              @keyup.enter="queryAllWidgets"
            />
            <el-select
              v-else-if="f.type === 'select'"
              v-model="filterValues[f.field]"
              :placeholder="`请选择${f.label}`"
              :popper-class="activeTheme === 'DARK' ? 'vb-bi-dark-popper' : ''"
              clearable
              style="width: 150px"
            >
              <el-option
                v-for="opt in dictMap[f.dictType || ''] || []"
                :key="opt.itemValue"
                :label="opt.label"
                :value="opt.itemValue"
              />
            </el-select>
            <el-date-picker
              v-else-if="f.type === 'date_range'"
              v-model="filterValues[f.field]"
              type="daterange"
              range-separator="至"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
              value-format="YYYY-MM-DD"
              :popper-class="activeTheme === 'DARK' ? 'vb-bi-dark-popper' : ''"
              style="width: 245px"
            />
          </template>
          <el-button type="primary" icon="Search" :loading="querying" @click="queryAllWidgets">查询</el-button>
          <el-button icon="RefreshRight" @click="resetFilters">重置</el-button>
        </template>
        <span v-else class="dashboard-title-text">{{ dashboard?.title || '数据分析看板' }}</span>
      </div>

      <div class="toolbar-right">
        <el-select
          v-model="refreshInterval"
          :popper-class="activeTheme === 'DARK' ? 'vb-bi-dark-popper' : ''"
          style="width: 120px"
          size="small"
          placeholder="自动刷新"
        >
          <el-option label="关闭自动刷新" :value="0" />
          <el-option label="每 30 秒" :value="30" />
          <el-option label="每 1 分钟" :value="60" />
          <el-option label="每 5 分钟" :value="300" />
        </el-select>
        <el-button size="small" icon="Refresh" :loading="querying" @click="queryAllWidgets">刷新</el-button>
        <el-button size="small" @click="toggleTheme">
          {{ activeTheme === 'DARK' ? '浅色' : '深色大屏' }}
        </el-button>
        <el-button size="small" icon="FullScreen" @click="toggleFullscreen">
          {{ isFullscreen ? '退出全屏' : '全屏' }}
        </el-button>
      </div>
    </div>

    <!-- 跨组件联动状态栏 -->
    <div v-if="activeCrossFilters.length" class="cross-filter-bar">
      <span class="cross-filter-label">当前联动筛选</span>
      <el-tag
        v-for="item in activeCrossFilters"
        :key="item.field"
        closable
        effect="plain"
        size="small"
        @close="clearCrossFilter(item.field)"
      >
        {{ item.label }} = {{ item.displayValue }}
      </el-tag>
      <el-button link type="primary" size="small" @click="clearAllCrossFilters">清除全部联动</el-button>
    </div>

    <!-- 12 栅格组件渲染区 -->
    <el-row :gutter="16">
      <el-col
        v-for="w in dashboard?.widgets || []"
        :key="w.id"
        :xs="24"
        :md="toElSpan(w.grid?.colSpan)"
        style="margin-bottom: 16px"
      >
        <!-- 多 Tab 容器组件 -->
        <el-card v-if="w.type === 'tabs'" shadow="never" class="widget-card">
          <template #header>
            <div class="widget-header">
              <span>{{ w.title }}</span>
            </div>
          </template>
          <el-tabs v-model="activeTabMap[w.id]">
            <el-tab-pane v-for="pane in w.tabs || []" :key="pane.id" :label="pane.label" :name="pane.id">
              <el-row :gutter="16">
                <el-col
                  v-for="child in pane.widgets || []"
                  :key="child.id"
                  :xs="24"
                  :md="toElSpan(child.grid?.colSpan)"
                  style="margin-bottom: 12px"
                >
                  <div class="nested-widget-box">
                    <div class="widget-header" style="margin-bottom: 10px">
                      <span>{{ child.title }}</span>
                      <div style="display: flex; gap: 6px">
                        <el-button
                          v-if="child.drillDown?.enabled && child.drillDown.reportCode"
                          size="small"
                          link
                          type="primary"
                          @click="jumpDrillDown(child)"
                        >
                          下钻报表
                        </el-button>
                        <el-button
                          v-if="child.type === 'table' && child.exportable && !previewSpec"
                          size="small"
                          type="primary"
                          plain
                          icon="Download"
                          :loading="exportingId === child.id"
                          @click="handleExport(child)"
                        >
                          导出 Excel
                        </el-button>
                      </div>
                    </div>

                    <!-- 嵌套子组件正文 -->
                    <div v-if="child.type === 'text'" class="text-widget-box" :style="{ textAlign: child.textAlign || 'left', color: child.accentColor || undefined }">
                      {{ child.textContent || '' }}
                    </div>
                    <ReportRenderer
                      v-else-if="child.type === 'report' && child.reportCode"
                      :report-code="child.reportCode"
                      :initial-filters="mergedFilters"
                      :embedded="true"
                    />
                    <div v-else-if="child.type === 'kpi'" class="kpi-box">
                      <div class="kpi-value">{{ formatValue(kpiResult(child.id)?.value, kpiResult(child.id)?.format) }}</div>
                      <div class="kpi-footer">
                        <span class="kpi-label">{{ kpiResult(child.id)?.label || child.title }}</span>
                        <span
                          v-if="kpiResult(child.id)?.growthRate !== null && kpiResult(child.id)?.growthRate !== undefined"
                          class="kpi-trend"
                          :class="Number(kpiResult(child.id)?.growthRate) >= 0 ? 'kpi-trend--up' : 'kpi-trend--down'"
                        >
                          {{ compareLabel(kpiResult(child.id)?.compareType) }}
                          {{ Number(kpiResult(child.id)?.growthRate) >= 0 ? '+' : '' }}{{ (Number(kpiResult(child.id)?.growthRate) * 100).toFixed(2) }}%
                        </span>
                      </div>
                      <div v-if="kpiResult(child.id)?.subLabel" class="kpi-sub">
                        {{ kpiResult(child.id)?.subLabel }} {{ formatValue(kpiResult(child.id)?.subValue, kpiResult(child.id)?.subFormat || undefined) }}
                      </div>
                    </div>
                    <BiChartWidget
                      v-else-if="isChartType(child.type)"
                      :type="child.type"
                      :chart-data="child.type === 'bar' || child.type === 'line' ? (widgetData[child.id] as ChartResult) : undefined"
                      :pie-data="child.type === 'pie' || child.type === 'funnel' ? (widgetData[child.id] as PieResult) : undefined"
                      :kpi-data="child.type === 'gauge' ? (widgetData[child.id] as KpiResult) : undefined"
                      :target-value="child.targetValue"
                      :chart-style="child.chartStyle"
                      :theme="activeTheme"
                      :height="`${child.grid?.height || 260}px`"
                      @point-click="(pt) => handleChartClick(child, pt)"
                    />
                    <el-table
                      v-else-if="child.type === 'table'"
                      :data="tableResult(child.id)?.rows || []"
                      border
                      stripe
                      max-height="380"
                    >
                      <el-table-column
                        v-for="col in tableResult(child.id)?.columns || []"
                        :key="col.field"
                        :prop="col.field"
                        :label="col.label"
                        :align="col.kind === 'metric' ? 'right' : 'left'"
                        min-width="120"
                      >
                        <template #default="{ row }">
                          {{
                            col.kind === 'metric'
                              ? formatValue(row[col.field], col.format)
                              : formatTableDimCell(child.id, col.dictType, row[col.field])
                          }}
                        </template>
                      </el-table-column>
                    </el-table>
                  </div>
                </el-col>
              </el-row>
            </el-tab-pane>
          </el-tabs>
        </el-card>

        <!-- 普通单卡片组件 -->
        <el-card v-else shadow="never" class="widget-card">
          <template #header>
            <div class="widget-header">
              <span>{{ w.title }}</span>
              <div style="display: flex; gap: 6px; align-items: center">
                <el-button
                  v-if="w.drillDown?.enabled && w.drillDown.reportCode"
                  size="small"
                  link
                  type="primary"
                  @click="jumpDrillDown(w)"
                >
                  下钻报表
                </el-button>
                <el-button
                  v-if="w.type === 'table' && w.exportable && !previewSpec"
                  size="small"
                  type="primary"
                  plain
                  icon="Download"
                  :loading="exportingId === w.id"
                  @click="handleExport(w)"
                >
                  导出 Excel
                </el-button>
              </div>
            </div>
          </template>

          <div
            v-if="w.type === 'text'"
            class="text-widget-box"
            :style="{ textAlign: w.textAlign || 'left', color: w.accentColor || undefined }"
          >
            {{ w.textContent || '' }}
          </div>

          <ReportRenderer
            v-else-if="w.type === 'report' && w.reportCode"
            :report-code="w.reportCode"
            :initial-filters="mergedFilters"
            :embedded="true"
          />

          <div v-else-if="w.type === 'kpi'" class="kpi-box">
            <div class="kpi-value">{{ formatValue(kpiResult(w.id)?.value, kpiResult(w.id)?.format) }}</div>
            <div class="kpi-footer">
              <span class="kpi-label">{{ kpiResult(w.id)?.label || w.title }}</span>
              <span
                v-if="kpiResult(w.id)?.growthRate !== null && kpiResult(w.id)?.growthRate !== undefined"
                class="kpi-trend"
                :class="Number(kpiResult(w.id)?.growthRate) >= 0 ? 'kpi-trend--up' : 'kpi-trend--down'"
              >
                {{ compareLabel(kpiResult(w.id)?.compareType) }}
                {{ Number(kpiResult(w.id)?.growthRate) >= 0 ? '+' : '' }}{{ (Number(kpiResult(w.id)?.growthRate) * 100).toFixed(2) }}%
              </span>
            </div>
            <div v-if="kpiResult(w.id)?.subLabel" class="kpi-sub">
              {{ kpiResult(w.id)?.subLabel }} {{ formatValue(kpiResult(w.id)?.subValue, kpiResult(w.id)?.subFormat || undefined) }}
            </div>
          </div>

          <BiChartWidget
            v-else-if="isChartType(w.type)"
            :type="w.type"
            :chart-data="w.type === 'bar' || w.type === 'line' ? (widgetData[w.id] as ChartResult) : undefined"
            :pie-data="w.type === 'pie' || w.type === 'funnel' ? (widgetData[w.id] as PieResult) : undefined"
            :kpi-data="w.type === 'gauge' ? (widgetData[w.id] as KpiResult) : undefined"
            :target-value="w.targetValue"
            :chart-style="w.chartStyle"
            :theme="activeTheme"
            :height="`${w.grid?.height || (w.type === 'gauge' ? 180 : 280)}px`"
            @point-click="(pt) => handleChartClick(w, pt)"
          />

          <el-table
            v-else-if="w.type === 'table'"
            :data="tableResult(w.id)?.rows || []"
            border
            stripe
            max-height="420"
          >
            <el-table-column
              v-for="col in tableResult(w.id)?.columns || []"
              :key="col.field"
              :prop="col.field"
              :label="col.label"
              :align="col.kind === 'metric' ? 'right' : 'left'"
              min-width="120"
            >
              <template #default="{ row }">
                {{
                  col.kind === 'metric'
                    ? formatValue(row[col.field], col.format)
                    : formatTableDimCell(w.id, col.dictType, row[col.field])
                }}
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
/**
 * 通用低代码 BI 看板渲染引擎：
 * 支持 10 类组件（KPI 含副指标与同环比、柱状/堆叠/条形、折线/面积、饼图/环形、漏斗、仪表盘、
 * 内嵌表格、嵌入式报表、纯文本标题卡、多 Tab 容器）、跨组件点击联动过滤、带参下钻报表、
 * 浅色/深色大屏主题切换、定时自动刷新与全屏展示。
 */
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { systemApi, type SysDictData } from '../api/system'
import BiChartWidget from './BiChartWidget.vue'
import ReportRenderer from './ReportRenderer.vue'
import {
  biApi,
  type ChartResult,
  type DashboardSpec,
  type KpiResult,
  type PieResult,
  type TableResult,
  type WidgetSpec
} from './api'

const props = defineProps<{
  dashboardCode?: string
  previewSpec?: DashboardSpec
}>()

const router = useRouter()
const containerRef = ref<HTMLDivElement>()
const loadingMeta = ref(false)
const querying = ref(false)
const exportingId = ref<string | null>(null)
const isFullscreen = ref(false)

const dashboard = ref<DashboardSpec | null>(null)
const activeTheme = ref<'LIGHT' | 'DARK'>('LIGHT')
const refreshInterval = ref<number>(0)
let refreshTimer: number | null = null

const dictMap = reactive<Record<string, SysDictData[]>>({})
const fieldLabels = reactive<Record<string, string>>({})
const filterValues = reactive<Record<string, unknown>>({})
const crossFilters = reactive<Record<string, { value: string; displayValue: string }>>({})
const widgetData = reactive<Record<string, unknown>>({})
const activeTabMap = reactive<Record<string, string>>({})

const mergedFilters = computed<Record<string, unknown>>(() => {
  const out: Record<string, unknown> = { ...filterValues }
  Object.entries(crossFilters).forEach(([k, entry]) => {
    if (entry.value !== '') out[k] = entry.value
  })
  return out
})

const activeCrossFilters = computed(() =>
  Object.entries(crossFilters)
    .filter(([, entry]) => entry.value !== '')
    .map(([field, entry]) => ({
      field,
      value: entry.value,
      displayValue: entry.displayValue,
      label: fieldLabels[field] || field
    }))
)

function toElSpan(colSpan?: number) {
  return Math.min(24, Math.max(4, (colSpan || 12) * 2))
}

function isChartType(type: string): type is 'bar' | 'line' | 'pie' | 'funnel' | 'gauge' {
  return type === 'bar' || type === 'line' || type === 'pie' || type === 'funnel' || type === 'gauge'
}

function kpiResult(id: string): KpiResult | undefined {
  return widgetData[id] as KpiResult | undefined
}

function tableResult(id: string): TableResult | undefined {
  return widgetData[id] as TableResult | undefined
}

function compareLabel(compareType?: string | null): string {
  if (compareType === 'YOY') return '同比'
  if (compareType === 'MOM') return '环比'
  if (compareType === 'PREV_PERIOD') return '较上期'
  return ''
}

function formatTableDimCell(widgetId: string, dictType: string | null | undefined, val: unknown): string {
  if (val === null || val === undefined || val === '') return '-'
  const raw = String(val)
  if (dictType) {
    const mapped = tableResult(widgetId)?.dictLabels?.[dictType]?.[raw]
    if (mapped) return mapped
  }
  return raw
}

function formatValue(val: unknown, format?: string): string {
  if (val === null || val === undefined || val === '') return '-'
  const num = Number(val)
  if (Number.isNaN(num)) return String(val)
  if (format === 'currency_cny') {
    return `¥${num.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
  }
  if (format === 'integer') {
    return Math.round(num).toLocaleString('zh-CN')
  }
  if (format === 'percent') {
    return `${(num * 100).toFixed(2)}%`
  }
  return num.toLocaleString('zh-CN', { maximumFractionDigits: 2 })
}

function collectDataWidgets(list: WidgetSpec[], sink: WidgetSpec[]) {
  for (const w of list) {
    if (w.type === 'tabs') {
      if (w.tabs?.length && !activeTabMap[w.id]) {
        activeTabMap[w.id] = w.tabs[0].id
      }
      w.tabs?.forEach((p) => collectDataWidgets(p.widgets || [], sink))
    } else if (w.type !== 'text' && w.type !== 'report') {
      sink.push(w)
    }
  }
}

async function loadDashboard() {
  loadingMeta.value = true
  try {
    if (props.previewSpec) {
      dashboard.value = props.previewSpec
      activeTheme.value = props.previewSpec.theme === 'DARK' ? 'DARK' : 'LIGHT'
      refreshInterval.value = props.previewSpec.refreshIntervalSeconds || 0
    } else if (props.dashboardCode) {
      const detail = await biApi.getDashboard(props.dashboardCode)
      dashboard.value = detail.dashboard
      activeTheme.value = detail.dashboard.theme === 'DARK' ? 'DARK' : 'LIGHT'
      refreshInterval.value = detail.dashboard.refreshIntervalSeconds || 0
      Object.values(detail.datasetFieldLabels || {}).forEach((labels) => {
        Object.assign(fieldLabels, labels)
      })
    } else {
      return
    }

    const dictTypes = Array.from(
      new Set(
        (dashboard.value.globalFilters || [])
          .map((f) => f.dictType)
          .filter((d): d is string => Boolean(d))
      )
    )
    await Promise.all(
      dictTypes.map(async (code) => {
        if (!dictMap[code]) {
          dictMap[code] = await systemApi.listDictItems(code)
        }
      })
    )
    await queryAllWidgets()
  } finally {
    loadingMeta.value = false
  }
}

async function queryAllWidgets() {
  if (!dashboard.value) return
  querying.value = true
  try {
    const dataWidgets: WidgetSpec[] = []
    collectDataWidgets(dashboard.value.widgets || [], dataWidgets)
    const payload = { ...mergedFilters.value }
    await Promise.all(
      dataWidgets.map(async (w) => {
        if (props.previewSpec) {
          widgetData[w.id] = await biApi.previewDashboardWidget(w, payload)
        } else {
          widgetData[w.id] = await biApi.queryWidget(dashboard.value!.code, w.id, payload)
        }
      })
    )
  } finally {
    querying.value = false
  }
}

function resetFilters() {
  Object.keys(filterValues).forEach((k) => {
    delete filterValues[k]
  })
  Object.keys(crossFilters).forEach((k) => {
    delete crossFilters[k]
  })
  queryAllWidgets()
}

function handleChartClick(w: WidgetSpec, pt: { name: string; rawValue: string; value: unknown }) {
  const dimField = w.type === 'bar' || w.type === 'line' ? w.xAxis : w.dimension
  if (w.crossFilterEnabled !== false && dimField) {
    if (crossFilters[dimField]?.value === pt.rawValue) {
      delete crossFilters[dimField]
    } else {
      crossFilters[dimField] = { value: pt.rawValue, displayValue: pt.name }
    }
    queryAllWidgets()
    return
  }
  if (w.drillDown?.enabled && w.drillDown.reportCode && !props.previewSpec) {
    const targetField = w.drillDown.targetField || dimField
    const query: Record<string, string> = {}
    if (targetField) query[targetField] = pt.rawValue
    router.push({ path: `/bi/report/${w.drillDown.reportCode}`, query })
  }
}

function jumpDrillDown(w: WidgetSpec) {
  if (!w.drillDown?.reportCode || props.previewSpec) return
  const query: Record<string, string> = {}
  const dimField = w.type === 'bar' || w.type === 'line' ? w.xAxis : w.dimension
  const targetField = w.drillDown.targetField || dimField
  if (targetField && crossFilters[targetField]?.value) {
    query[targetField] = crossFilters[targetField].value
  }
  Object.entries(filterValues).forEach(([k, v]) => {
    if (Array.isArray(v)) {
      query[k] = v.join(',')
    } else if (v !== undefined && v !== null && v !== '') {
      query[k] = String(v)
    }
  })
  router.push({ path: `/bi/report/${w.drillDown.reportCode}`, query })
}

function clearCrossFilter(field: string) {
  delete crossFilters[field]
  queryAllWidgets()
}

function clearAllCrossFilters() {
  Object.keys(crossFilters).forEach((k) => {
    delete crossFilters[k]
  })
  queryAllWidgets()
}

function toggleTheme() {
  activeTheme.value = activeTheme.value === 'DARK' ? 'LIGHT' : 'DARK'
}

async function toggleFullscreen() {
  if (!containerRef.value) return
  if (!document.fullscreenElement) {
    await containerRef.value.requestFullscreen?.()
  } else {
    await document.exitFullscreen?.()
  }
}

function onFullscreenChange() {
  isFullscreen.value = Boolean(document.fullscreenElement)
}

function setupRefreshTimer() {
  if (refreshTimer !== null) {
    window.clearInterval(refreshTimer)
    refreshTimer = null
  }
  if (refreshInterval.value > 0) {
    refreshTimer = window.setInterval(() => {
      queryAllWidgets()
    }, refreshInterval.value * 1000)
  }
}

async function handleExport(w: WidgetSpec) {
  if (!dashboard.value || props.previewSpec) return
  exportingId.value = w.id
  try {
    await biApi.exportWidget(dashboard.value.code, w.id, { ...mergedFilters.value }, w.title)
  } finally {
    exportingId.value = null
  }
}

watch(refreshInterval, setupRefreshTimer)
watch(() => props.dashboardCode, loadDashboard)
watch(() => props.previewSpec, loadDashboard, { deep: true })

onMounted(() => {
  document.addEventListener('fullscreenchange', onFullscreenChange)
  loadDashboard()
  setupRefreshTimer()
})

onBeforeUnmount(() => {
  document.removeEventListener('fullscreenchange', onFullscreenChange)
  if (refreshTimer !== null) {
    window.clearInterval(refreshTimer)
  }
})
</script>

<style scoped>
.dashboard-shell {
  padding: 4px;
  border-radius: 8px;
  transition: background-color 0.25s ease;
}

.dashboard-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}

.toolbar-left {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.toolbar-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.dashboard-title-text {
  font-size: 16px;
  font-weight: 700;
}

.cross-filter-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
  padding: 8px 12px;
  border-radius: 6px;
  background: rgba(59, 130, 246, 0.08);
  font-size: 13px;
}

.cross-filter-label {
  font-weight: 600;
  color: #3b82f6;
}

.widget-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 600;
}

.nested-widget-box {
  padding: 8px 4px;
}

.text-widget-box {
  padding: 12px 6px;
  font-size: 14px;
  line-height: 1.7;
  white-space: pre-wrap;
}

.kpi-box {
  padding: 14px 4px;
}

.kpi-value {
  font-size: 28px;
  font-weight: 700;
  color: #0f172a;
  line-height: 1.3;
}

.kpi-footer {
  margin-top: 6px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.kpi-label {
  font-size: 13px;
  color: #64748b;
}

.kpi-sub {
  margin-top: 6px;
  font-size: 12px;
  color: #64748b;
}

.kpi-trend {
  font-size: 12px;
  font-weight: 600;
}

.kpi-trend--up {
  color: #16a34a;
}

.kpi-trend--down {
  color: #dc2626;
}

/* 深色大屏主题 */
.dashboard-dark {
  background: linear-gradient(135deg, #0b1120 0%, #0f172a 55%, #172554 100%);
  padding: 16px;
  min-height: calc(100vh - 100px);
  color: #e2e8f0;
}

.dashboard-dark :deep(.page-card),
.dashboard-dark :deep(.el-card) {
  background: rgba(15, 23, 42, 0.86);
  border-color: rgba(56, 189, 248, 0.22);
  color: #e2e8f0;
}

.dashboard-dark :deep(.el-card__header) {
  border-bottom-color: rgba(148, 163, 184, 0.16);
  color: #f8fafc;
}

.dashboard-dark .kpi-value {
  color: #38bdf8;
}

.dashboard-dark .kpi-label,
.dashboard-dark .kpi-sub {
  color: #94a3b8;
}

.dashboard-dark :deep(.el-tabs__item) {
  color: #94a3b8;
}

.dashboard-dark :deep(.el-tabs__item.is-active) {
  color: #38bdf8;
}

.dashboard-dark :deep(.el-tabs__nav-wrap::after) {
  background-color: rgba(148, 163, 184, 0.2);
}

.dashboard-dark :deep(.el-input__wrapper),
.dashboard-dark :deep(.el-select__wrapper),
.dashboard-dark :deep(.el-date-editor.el-input__wrapper) {
  background-color: rgba(30, 41, 59, 0.9);
  box-shadow: 0 0 0 1px rgba(148, 163, 184, 0.3) inset;
  color: #e2e8f0;
}

.dashboard-dark :deep(.el-input__inner),
.dashboard-dark :deep(.el-range-input),
.dashboard-dark :deep(.el-range-separator),
.dashboard-dark :deep(.el-select__selected-item),
.dashboard-dark :deep(.el-select__placeholder) {
  color: #e2e8f0;
  background-color: transparent;
}

.dashboard-dark :deep(.el-button:not(.el-button--primary):not(.is-link)) {
  --el-button-bg-color: rgba(30, 41, 59, 0.9);
  --el-button-border-color: rgba(148, 163, 184, 0.35);
  --el-button-text-color: #e2e8f0;
  --el-button-hover-bg-color: rgba(51, 65, 85, 0.95);
  --el-button-hover-border-color: #38bdf8;
  --el-button-hover-text-color: #f8fafc;
}

.dashboard-dark :deep(.el-button--primary.is-plain) {
  --el-button-bg-color: rgba(14, 116, 144, 0.25);
  --el-button-border-color: rgba(56, 189, 248, 0.45);
  --el-button-text-color: #38bdf8;
  --el-button-hover-bg-color: rgba(14, 116, 144, 0.45);
  --el-button-hover-border-color: #38bdf8;
  --el-button-hover-text-color: #f8fafc;
}

.dashboard-dark :deep(.el-table),
.dashboard-dark :deep(.el-table tr),
.dashboard-dark :deep(.el-table th.el-table__cell),
.dashboard-dark :deep(.el-table td.el-table__cell) {
  background-color: rgba(15, 23, 42, 0.85);
  color: #e2e8f0;
  border-color: rgba(148, 163, 184, 0.18);
}

.dashboard-dark :deep(.el-table--striped .el-table__body tr.el-table__row--striped td.el-table__cell) {
  background-color: rgba(30, 41, 59, 0.65);
}

.dashboard-dark :deep(.el-table__footer-wrapper td.el-table__cell) {
  background-color: rgba(30, 41, 59, 0.95);
  color: #38bdf8;
}

.dashboard-dark :deep(.el-form-item__label),
.dashboard-dark :deep(.el-pagination) {
  color: #cbd5e1;
}
</style>
