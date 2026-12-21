<template>
  <div v-loading="loadingMeta" :class="embedded ? '' : 'page-card'">
    <!-- 顶部查询条件 -->
    <template v-if="activeFilters.length">
      <div class="section-title">
        <el-icon><Search /></el-icon>
        <span>查询条件</span>
      </div>
      <el-form :inline="true" class="filter-bar">
        <el-form-item v-for="f in activeFilters" :key="f.field" :label="f.label">
          <el-input
            v-if="f.type === 'text'"
            v-model="filterValues[f.field]"
            :placeholder="`请输入${f.label}`"
            clearable
            style="width: 200px"
            @keyup.enter="handleSearch"
          />
          <el-select
            v-else-if="f.type === 'select'"
            v-model="filterValues[f.field]"
            :placeholder="`请选择${f.label}`"
            clearable
            style="width: 170px"
          >
            <el-option
              v-for="opt in dictOptionsMap[f.dictType || ''] || []"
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
          <div v-else-if="f.type === 'number_range'" style="display: flex; align-items: center; gap: 6px">
            <el-input
              v-model="numberRangeMap[f.field].start"
              placeholder="最小值"
              clearable
              style="width: 95px"
            />
            <span>至</span>
            <el-input
              v-model="numberRangeMap[f.field].end"
              placeholder="最大值"
              clearable
              style="width: 95px"
            />
          </div>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" :loading="querying" @click="handleSearch">查询</el-button>
          <el-button icon="RefreshRight" @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>
    </template>

    <div class="section-title" style="justify-content: space-between">
      <div style="display: flex; align-items: center; gap: 6px">
        <el-icon><List /></el-icon>
        <span>{{ activeTitle || '数据列表' }}</span>
      </div>
      <div v-if="reportCode" style="display: flex; gap: 8px">
        <el-button size="small" type="primary" plain icon="Download" :loading="exporting === 'xlsx'" @click="handleExport('xlsx')">
          导出 Excel
        </el-button>
        <el-button size="small" icon="Download" :loading="exporting === 'csv'" @click="handleExport('csv')">
          导出 CSV
        </el-button>
      </div>
    </div>

    <el-table
      :data="result?.rows || []"
      v-loading="querying"
      border
      stripe
      :show-summary="summaryEnabled && Boolean(result?.summaryRow)"
      :summary-method="getSummaries"
      @sort-change="handleSortChange"
    >
      <template v-for="(item, idx) in groupedColumns" :key="idx">
        <!-- 二级分组表头 -->
        <el-table-column v-if="item.type === 'group'" :label="item.title" align="center">
          <el-table-column
            v-for="col in item.cols"
            :key="col.field"
            :prop="col.field"
            :label="col.label"
            :align="col.align"
            :width="col.width || undefined"
            :min-width="col.width ? undefined : 120"
            :fixed="col.fixed || undefined"
            :sortable="col.sortable ? 'custom' : false"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              <span :style="getCellStyle(col, row[col.field])">
                {{ formatCell(col, row[col.field]) }}
              </span>
            </template>
          </el-table-column>
        </el-table-column>

        <!-- 普通单层表头 -->
        <el-table-column
          v-else
          :prop="item.col.field"
          :label="item.col.label"
          :align="item.col.align"
          :width="item.col.width || undefined"
          :min-width="item.col.width ? undefined : 120"
          :fixed="item.col.fixed || undefined"
          :sortable="item.col.sortable ? 'custom' : false"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            <span :style="getCellStyle(item.col, row[item.col.field])">
              {{ formatCell(item.col, row[item.col.field]) }}
            </span>
          </template>
        </el-table-column>
      </template>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="size"
        :page-sizes="PAGE_SIZE_OPTIONS"
        :total="result?.total || 0"
        :layout="PAGINATION_LAYOUT"
        @size-change="handleSearch"
        @current-change="queryData"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 通用低代码 BI 报表渲染引擎：
 * 支持明细表、分组汇总表（含同环比列）与交叉透视表，内置多级分组表头、字典翻译、条件高亮、
 * 底部精确合计行、后端排序分页与 Excel/CSV 导出。
 */
import { computed, onMounted, reactive, ref, watch, type CSSProperties } from 'vue'
import { systemApi, type SysDictData } from '../api/system'
import {
  DEFAULT_PAGE,
  DEFAULT_PAGE_SIZE,
  PAGE_SIZE_OPTIONS,
  PAGINATION_LAYOUT
} from '../constants/ui'
import {
  biApi,
  type GlobalFilterDef,
  type HighlightRule,
  type ReportColumnMeta,
  type ReportQueryResult,
  type ReportSaveReq,
  type ReportSpec
} from './api'

const props = defineProps<{
  reportCode?: string
  previewSpec?: ReportSaveReq
  initialFilters?: Record<string, unknown>
  embedded?: boolean
}>()

type HeaderNode =
  | { type: 'single'; col: ReportColumnMeta }
  | { type: 'group'; title: string; cols: ReportColumnMeta[] }

const loadingMeta = ref(false)
const querying = ref(false)
const exporting = ref<'xlsx' | 'csv' | null>(null)

const runtimeMeta = ref<ReportSpec | null>(null)
const result = ref<ReportQueryResult | null>(null)
const dictOptionsMap = reactive<Record<string, SysDictData[]>>({})
const filterValues = reactive<Record<string, unknown>>({})
const numberRangeMap = reactive<Record<string, { start: string; end: string }>>({})

const page = ref(DEFAULT_PAGE)
const size = ref(DEFAULT_PAGE_SIZE)
const sortField = ref<string | undefined>(undefined)
const sortDir = ref<string | undefined>(undefined)

const activeTitle = computed(() =>
  props.previewSpec ? props.previewSpec.title : runtimeMeta.value?.title
)

const activeFilters = computed<GlobalFilterDef[]>(() =>
  props.previewSpec ? props.previewSpec.filters || [] : runtimeMeta.value?.filters || []
)

const summaryEnabled = computed(() =>
  props.previewSpec ? props.previewSpec.summaryEnabled !== false : runtimeMeta.value?.summaryEnabled !== false
)

/** 将相邻同 groupTitle 的列合并为二级表头结构 */
const groupedColumns = computed<HeaderNode[]>(() => {
  const cols = result.value?.columns || []
  const nodes: HeaderNode[] = []
  let i = 0
  while (i < cols.length) {
    const cur = cols[i]
    const gTitle = cur.groupTitle?.trim()
    if (!gTitle) {
      nodes.push({ type: 'single', col: cur })
      i++
    } else {
      const groupCols: ReportColumnMeta[] = [cur]
      let j = i + 1
      while (j < cols.length && cols[j].groupTitle?.trim() === gTitle) {
        groupCols.push(cols[j])
        j++
      }
      nodes.push({ type: 'group', title: gTitle, cols: groupCols })
      i = j
    }
  }
  return nodes
})

/** 初始化筛选器默认值及下钻初始参数 */
async function prepareFilters() {
  for (const f of activeFilters.value) {
    if (f.type === 'number_range' && !numberRangeMap[f.field]) {
      numberRangeMap[f.field] = { start: '', end: '' }
    }
    if (props.initialFilters && props.initialFilters[f.field] !== undefined) {
      filterValues[f.field] = props.initialFilters[f.field]
    }
  }
  const dictTypes = Array.from(
    new Set(activeFilters.value.map((f) => f.dictType).filter((d): d is string => Boolean(d)))
  )
  await Promise.all(
    dictTypes.map(async (code) => {
      if (!dictOptionsMap[code]) {
        dictOptionsMap[code] = await systemApi.listDictItems(code)
      }
    })
  )
}

function buildFilterPayload(): Record<string, unknown> {
  const payload: Record<string, unknown> = { ...filterValues }
  for (const f of activeFilters.value) {
    if (f.type === 'number_range' && numberRangeMap[f.field]) {
      const { start, end } = numberRangeMap[f.field]
      if (start || end) {
        payload[f.field] = { start, end }
      }
    }
  }
  return payload
}

/** 加载报表元数据并执行首屏查询 */
async function loadReport() {
  loadingMeta.value = true
  try {
    if (props.reportCode) {
      const meta = await biApi.getRuntimeReportMeta(props.reportCode)
      runtimeMeta.value = meta
      size.value = meta.pageSize || DEFAULT_PAGE_SIZE
    } else if (props.previewSpec) {
      size.value = props.previewSpec.pageSize || DEFAULT_PAGE_SIZE
    }
    page.value = DEFAULT_PAGE
    await prepareFilters()
    await queryData()
  } finally {
    loadingMeta.value = false
  }
}

/** 执行报表数据查询 */
async function queryData() {
  querying.value = true
  try {
    const req = {
      page: page.value,
      size: size.value,
      filters: buildFilterPayload(),
      sortField: sortField.value,
      sortDir: sortDir.value
    }
    if (props.previewSpec) {
      result.value = await biApi.previewReport({
        report: props.previewSpec,
        ...req
      })
    } else if (props.reportCode) {
      result.value = await biApi.queryRuntimeReport(props.reportCode, req)
    }
  } finally {
    querying.value = false
  }
}

function handleSearch() {
  page.value = DEFAULT_PAGE
  queryData()
}

function handleReset() {
  Object.keys(filterValues).forEach((k) => {
    delete filterValues[k]
  })
  Object.keys(numberRangeMap).forEach((k) => {
    numberRangeMap[k] = { start: '', end: '' }
  })
  handleSearch()
}

function handleSortChange(evt: { prop?: string; order?: 'ascending' | 'descending' | null }) {
  if (!evt.prop || !evt.order) {
    sortField.value = undefined
    sortDir.value = undefined
  } else {
    sortField.value = evt.prop
    sortDir.value = evt.order === 'descending' ? 'DESC' : 'ASC'
  }
  page.value = DEFAULT_PAGE
  queryData()
}

async function handleExport(format: 'xlsx' | 'csv') {
  if (!props.reportCode) return
  exporting.value = format
  try {
    await biApi.exportRuntimeReport(
      props.reportCode,
      format,
      {
        page: page.value,
        size: size.value,
        filters: buildFilterPayload(),
        sortField: sortField.value,
        sortDir: sortDir.value
      },
      activeTitle.value || props.reportCode
    )
  } finally {
    exporting.value = null
  }
}

function formatCell(col: ReportColumnMeta, rawVal: unknown): string {
  if (rawVal === null || rawVal === undefined || rawVal === '') {
    return '-'
  }
  if (col.dictType && result.value?.dictLabels?.[col.dictType]) {
    const mapped = result.value.dictLabels[col.dictType][String(rawVal)]
    if (mapped) return mapped
  }
  const num = Number(rawVal)
  if (!Number.isNaN(num) && ['currency_cny', 'integer', 'percent', 'number'].includes(col.format)) {
    if (col.format === 'currency_cny') {
      return `¥${num.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
    }
    if (col.format === 'integer') {
      return Math.round(num).toLocaleString('zh-CN')
    }
    if (col.format === 'percent') {
      return `${(num * 100).toFixed(2)}%`
    }
    return num.toLocaleString('zh-CN', { maximumFractionDigits: 2 })
  }
  return String(rawVal)
}

function matchHighlightRule(rule: HighlightRule, rawVal: unknown): boolean {
  if (rawVal === null || rawVal === undefined || rule.threshold === undefined || rule.threshold === '') {
    return false
  }
  const numVal = Number(rawVal)
  const numThresh = Number(rule.threshold)
  const numeric = !Number.isNaN(numVal) && !Number.isNaN(numThresh)
  switch (rule.operator) {
    case 'GT':
      return numeric ? numVal > numThresh : String(rawVal) > rule.threshold
    case 'GTE':
      return numeric ? numVal >= numThresh : String(rawVal) >= rule.threshold
    case 'LT':
      return numeric ? numVal < numThresh : String(rawVal) < rule.threshold
    case 'LTE':
      return numeric ? numVal <= numThresh : String(rawVal) <= rule.threshold
    case 'EQ':
      return numeric ? numVal === numThresh : String(rawVal) === rule.threshold
    case 'NE':
      return numeric ? numVal !== numThresh : String(rawVal) !== rule.threshold
    default:
      return false
  }
}

function getCellStyle(col: ReportColumnMeta, rawVal: unknown): CSSProperties {
  const rules = col.highlightRules || []
  for (const rule of rules) {
    if (matchHighlightRule(rule, rawVal)) {
      const style: CSSProperties = { fontWeight: 600 }
      if (rule.textColor) style.color = rule.textColor
      if (rule.bgColor) {
        style.backgroundColor = rule.bgColor
        style.padding = '2px 8px'
        style.borderRadius = '4px'
        style.display = 'inline-block'
      }
      return style
    }
  }
  return {}
}

/** 从后端返回的精确合计行填充表格底部合计 */
function getSummaries(param: { columns: Array<{ property?: string }> }): string[] {
  const summary = result.value?.summaryRow
  if (!summary) return []
  const colMetaMap = new Map((result.value?.columns || []).map((c) => [c.field, c]))
  return param.columns.map((tableCol, idx) => {
    const field = tableCol.property
    if (!field) return idx === 0 ? '合计' : ''
    const val = summary[field]
    if (val === undefined || val === null) {
      return idx === 0 ? '合计' : ''
    }
    if (val === '合计') return '合计'
    const meta = colMetaMap.get(field)
    return meta ? formatCell(meta, val) : String(val)
  })
}

defineExpose({ refresh: queryData })

onMounted(loadReport)
watch(() => props.reportCode, loadReport)
watch(
  () => props.initialFilters,
  async (next) => {
    if (!props.embedded) return
    Object.keys(filterValues).forEach((k) => {
      delete filterValues[k]
    })
    if (next) {
      Object.entries(next).forEach(([k, v]) => {
        if (v !== undefined && v !== null && v !== '') {
          filterValues[k] = v
        }
      })
    }
    page.value = DEFAULT_PAGE
    await queryData()
  },
  { deep: true }
)
</script>
