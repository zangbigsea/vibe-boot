<template>
  <div v-loading="loadingMeta">
    <!-- 顶部全局筛选栏 -->
    <div v-if="dashboard?.globalFilters?.length" class="page-card" style="margin-bottom: 16px">
      <div class="filter-bar" style="margin-bottom: 0">
        <template v-for="f in dashboard.globalFilters" :key="f.field">
          <el-input
            v-if="f.type === 'text'"
            v-model="filterValues[f.field]"
            :placeholder="`请输入${f.label}`"
            clearable
            style="width: 200px"
          />
          <el-select
            v-else-if="f.type === 'select'"
            v-model="filterValues[f.field]"
            :placeholder="`请选择${f.label}`"
            clearable
            style="width: 160px"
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
            style="width: 260px"
          />
        </template>
        <el-button type="primary" icon="Search" :loading="querying" @click="queryAllWidgets">查询</el-button>
        <el-button icon="RefreshRight" @click="resetFilters">重置</el-button>
      </div>
    </div>

    <!-- 12 栅格声明式看板内容区（映射至 Element Plus 24 栅格） -->
    <el-row :gutter="16">
      <el-col
        v-for="w in dashboard?.widgets || []"
        :key="w.id"
        :xs="24"
        :md="Math.min(24, Math.max(2, (w.grid?.colSpan || 12) * 2))"
        style="margin-bottom: 16px"
      >
        <el-card shadow="never">
          <template #header>
            <div class="widget-header">
              <span>{{ w.title }}</span>
              <el-button
                v-if="w.type === 'table' && w.exportable"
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
          </template>

          <!-- KPI 卡片（支持可选同环比涨跌展示） -->
          <div v-if="w.type === 'kpi'" class="kpi-box">
            <div class="kpi-value">{{ formatValue(kpiResult(w.id)?.value, kpiResult(w.id)?.format) }}</div>
            <div class="kpi-footer">
              <span class="kpi-label">{{ kpiResult(w.id)?.label || w.title }}</span>
              <span
                v-if="kpiResult(w.id)?.growthRate !== null && kpiResult(w.id)?.growthRate !== undefined"
                class="kpi-trend"
                :class="Number(kpiResult(w.id)?.growthRate) >= 0 ? 'kpi-trend--up' : 'kpi-trend--down'"
              >
                {{ compareLabel(kpiResult(w.id)?.compareType) }}
                {{ Number(kpiResult(w.id)?.growthRate) >= 0 ? '+' : '' }}
                {{ (Number(kpiResult(w.id)?.growthRate) * 100).toFixed(2) }}%
              </span>
            </div>
          </div>

          <!-- 柱状图 / 折线图 / 饼图 -->
          <BiChartWidget
            v-else-if="w.type === 'bar' || w.type === 'line' || w.type === 'pie'"
            :type="w.type"
            :chart-data="w.type !== 'pie' ? (widgetData[w.id] as ChartResult) : undefined"
            :pie-data="w.type === 'pie' ? (widgetData[w.id] as PieResult) : undefined"
          />

          <!-- 明细/汇总数据表格 -->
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
                {{ col.kind === 'metric' ? formatValue(row[col.field], col.format) : (row[col.field] ?? '-') }}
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
 * 通用声明式 BI 看板与报表渲染引擎：
 * 根据后端下发的 DashboardSpec 自动生成顶部筛选栏、KPI 指标卡（含同环比趋势）、ECharts 图表与可导出 Excel 的明细报表。
 */
import { onMounted, reactive, ref, watch } from 'vue'
import { systemApi, type SysDictData } from '../api/system'
import BiChartWidget from './BiChartWidget.vue'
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
  dashboardCode: string
}>()

const loadingMeta = ref(false)
const querying = ref(false)
const exportingId = ref<string | null>(null)
const dashboard = ref<DashboardSpec | null>(null)
const dictMap = reactive<Record<string, SysDictData[]>>({})
const filterValues = reactive<Record<string, unknown>>({})
const widgetData = reactive<Record<string, unknown>>({})

/** 类型收窄辅助：获取 KPI 组件结果 */
function kpiResult(id: string): KpiResult | undefined {
  return widgetData[id] as KpiResult | undefined
}

/** 类型收窄辅助：获取表格组件结果 */
function tableResult(id: string): TableResult | undefined {
  return widgetData[id] as TableResult | undefined
}

/** 格式化同环比类型标签 */
function compareLabel(compareType?: string | null): string {
  if (compareType === 'YOY') return '同比'
  if (compareType === 'MOM') return '环比'
  if (compareType === 'PREV_PERIOD') return '较上期'
  return ''
}

/** 按指标声明格式格式化数值 */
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

/** 加载看板定义及筛选器关联的字典选项 */
async function loadDashboard() {
  if (!props.dashboardCode) return
  loadingMeta.value = true
  try {
    const detail = await biApi.getDashboard(props.dashboardCode)
    dashboard.value = detail.dashboard

    const dictTypes = Array.from(
      new Set(
        (detail.dashboard.globalFilters || [])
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

/** 并发查询看板内全部组件的最新数据 */
async function queryAllWidgets() {
  if (!dashboard.value) return
  querying.value = true
  try {
    const payload = { ...filterValues }
    await Promise.all(
      dashboard.value.widgets.map(async (w) => {
        widgetData[w.id] = await biApi.queryWidget(dashboard.value!.code, w.id, payload)
      })
    )
  } finally {
    querying.value = false
  }
}

/** 清空全部筛选条件并重新查询 */
async function resetFilters() {
  Object.keys(filterValues).forEach((k) => {
    delete filterValues[k]
  })
  await queryAllWidgets()
}

/** 触发指定表格组件的 Excel 导出下载 */
async function handleExport(w: WidgetSpec) {
  if (!dashboard.value) return
  exportingId.value = w.id
  try {
    await biApi.exportWidget(dashboard.value.code, w.id, { ...filterValues }, w.title)
  } finally {
    exportingId.value = null
  }
}

onMounted(loadDashboard)
watch(() => props.dashboardCode, loadDashboard)
</script>

<style scoped>
.widget-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 600;
}

.kpi-box {
  padding: 12px 4px;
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
</style>
