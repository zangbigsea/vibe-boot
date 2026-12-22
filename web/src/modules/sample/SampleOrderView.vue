<template>
  <div class="page-card">
    <div class="section-title">
      <el-icon><Search /></el-icon>
      <span>查询条件</span>
    </div>
    <el-form :inline="true" :model="query" class="filter-bar">
      <el-form-item label="订单关键字">
        <el-input
          v-model="query.keyword"
          placeholder="请输入订单编号或客户名称"
          clearable
          style="width: 220px"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="所属大区">
        <el-select v-model="query.region" placeholder="请选择所属大区" clearable style="width: 150px">
          <el-option v-for="d in regionDict" :key="d.itemValue" :label="d.label" :value="d.itemValue" />
        </el-select>
      </el-form-item>
      <el-form-item label="订单状态">
        <el-select v-model="query.status" placeholder="请选择订单状态" clearable style="width: 150px">
          <el-option v-for="d in statusDict" :key="d.itemValue" :label="d.label" :value="d.itemValue" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleSearch">查询</el-button>
        <el-button icon="RefreshRight" @click="handleReset">重置</el-button>
      </el-form-item>
    </el-form>

    <div class="section-title">
      <el-icon><List /></el-icon>
      <span>数据列表</span>
    </div>
    <div class="toolbar-bar">
      <el-button v-perm="'sample:order:create'" size="small" type="primary" icon="Plus" @click="openCreate">
        新增订单
      </el-button>
      <el-button v-perm="'sample:order:create'" size="small" icon="Upload" @click="openImportDialog">
        导入 Excel
      </el-button>
      <el-button
        v-perm="'sample:order:list'"
        size="small"
        icon="Download"
        :loading="exporting"
        @click="handleExport"
      >
        导出 Excel
      </el-button>
    </div>

    <el-table :data="rows" v-loading="loading" border stripe>
      <el-table-column prop="orderNo" label="订单编号" width="150" align="left" fixed="left" />
      <el-table-column prop="customerName" label="客户名称" min-width="180" align="left" />
      <el-table-column label="所属大区" width="100" align="center">
        <template #default="{ row }">
          {{ dictLabel(regionDict, row.region) }}
        </template>
      </el-table-column>
      <el-table-column label="订单金额" width="140" align="right">
        <template #default="{ row }">
          ¥{{ Number(row.amount).toLocaleString('zh-CN', { minimumFractionDigits: 2 }) }}
        </template>
      </el-table-column>
      <el-table-column label="状态" width="120" align="center">
        <template #default="{ row }">
          <span class="status-dot-wrap">
            <span
              class="status-dot"
              :class="row.status === 'CANCELLED' ? 'status-dot--inactive' : 'status-dot--active'"
            />
            <span>{{ dictLabel(statusDict, row.status) }}</span>
          </span>
        </template>
      </el-table-column>
      <el-table-column prop="orderDate" label="下单日期" :width="DATE_COL_WIDTH" align="center" />
      <el-table-column prop="remark" label="备注" min-width="160" align="left" show-overflow-tooltip />
      <el-table-column label="操作" :width="ACTION_COL_WIDTH_DOUBLE" align="center" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'sample:order:update'" size="small" type="primary" link icon="Edit" @click="openEdit(row)">
            编辑
          </el-button>
          <el-popconfirm title="确定删除该订单？" @confirm="handleDelete(row.id)">
            <template #reference>
              <el-button v-perm="'sample:order:delete'" size="small" type="danger" link icon="Delete">
                删除
              </el-button>
            </template>
          </el-popconfirm>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :page-sizes="PAGE_SIZE_OPTIONS"
        :total="total"
        :layout="PAGINATION_LAYOUT"
        @size-change="handleSearch"
        @current-change="loadData"
      />
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑示例订单' : '新增示例订单'"
      width="720px"
      :close-on-press-escape="true"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="92px" label-position="left" require-asterisk-position="right">
        <el-divider content-position="left">订单基本信息</el-divider>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="订单编号" prop="orderNo">
              <el-input
                v-model="form.orderNo"
                :readonly="Boolean(editingId)"
                placeholder="请输入订单编号（如 ORD-2026-010）"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="客户名称" prop="customerName">
              <el-input v-model="form.customerName" placeholder="请输入客户名称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="所属大区" prop="region">
              <el-select v-model="form.region" placeholder="请选择所属大区" style="width: 100%">
                <el-option v-for="d in regionDict" :key="d.itemValue" :label="d.label" :value="d.itemValue" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="订单金额" prop="amount">
              <el-input-number v-model="form.amount" :min="0.01" :precision="2" placeholder="请输入订单金额" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>

        <el-divider content-position="left">进度与备注</el-divider>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="订单状态" prop="status">
              <el-select v-model="form.status" placeholder="请选择订单状态" style="width: 100%">
                <el-option v-for="d in statusDict" :key="d.itemValue" :label="d.label" :value="d.itemValue" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="下单日期" prop="orderDate">
              <el-date-picker
                v-model="form.orderDate"
                type="date"
                value-format="YYYY-MM-DD"
                placeholder="请选择下单日期"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注">
              <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="请输入备注信息" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">关闭</el-button>
        <el-button type="primary" :loading="saving" @click="saveOrder">保存</el-button>
      </template>
    </el-dialog>

    <!-- 批量导入 Excel 弹窗 -->
    <el-dialog v-model="importVisible" title="批量导入示例订单" width="620px" :close-on-press-escape="true">
      <div style="margin-bottom: 12px; display: flex; align-items: center; justify-content: space-between; gap: 12px">
        <span style="font-size: 13px; color: #475569">请先下载标准模板，按必填要求填写后上传 .xlsx 文件</span>
        <el-button size="small" icon="Download" :loading="downloadingTpl" @click="handleDownloadTemplate">
          下载导入模板
        </el-button>
      </div>
      <el-upload
        drag
        :show-file-list="false"
        accept=".xlsx"
        :http-request="handleImportUpload"
        :disabled="importing"
      >
        <el-icon style="font-size: 32px; color: #64748b"><UploadFilled /></el-icon>
        <div class="el-upload__text">将 .xlsx 文件拖到此处，或 <em>点击选择文件</em></div>
      </el-upload>

      <div v-if="importResult" style="margin-top: 16px">
        <el-alert
          :type="importResult.failureCount === 0 ? 'success' : 'warning'"
          :closable="false"
          show-icon
          :title="`共解析 ${importResult.totalRows} 行，成功导入 ${importResult.successCount} 行，失败 ${importResult.failureCount} 行`"
        />
        <el-table
          v-if="importResult.errors.length"
          :data="importResult.errors"
          border
          size="small"
          max-height="220"
          style="margin-top: 10px"
        >
          <el-table-column prop="rowNum" label="Excel 行号" width="100" align="center" />
          <el-table-column prop="message" label="失败原因" min-width="260" align="left" />
        </el-table>
      </div>

      <template #footer>
        <el-button @click="importVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
/**
 * 示例销售订单管理页面（黄金业务模块前端范例）：
 * 严格遵循 docs/standards/UI-STANDARD.md：统一分页(10条/页)、查询/列表标题、列对齐与固定宽度、无冒号标签与状态圆点。
 */
import { onMounted, reactive, ref } from 'vue'
import type { FormInstance, FormRules, UploadRequestOptions } from 'element-plus'
import { systemApi, type SysDictData } from '@/core/api/system'
import {
  ACTION_COL_WIDTH_DOUBLE,
  DATE_COL_WIDTH,
  DEFAULT_PAGE,
  DEFAULT_PAGE_SIZE,
  PAGE_SIZE_OPTIONS,
  PAGINATION_LAYOUT
} from '@/core/constants/ui'
import { uiNotify } from '@/core/utils/notify'
import { sampleOrderApi, type ExcelImportResult, type SampleOrder } from './api'

const loading = ref(false)
const saving = ref(false)
const exporting = ref(false)
const importVisible = ref(false)
const importing = ref(false)
const downloadingTpl = ref(false)
const importResult = ref<ExcelImportResult | null>(null)
const rows = ref<SampleOrder[]>([])
const total = ref(0)
const regionDict = ref<SysDictData[]>([])
const statusDict = ref<SysDictData[]>([])

const query = reactive({
  page: DEFAULT_PAGE,
  size: DEFAULT_PAGE_SIZE,
  keyword: '',
  status: '',
  region: ''
})
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInstance>()

const form = reactive({
  orderNo: '',
  customerName: '',
  region: 'EAST',
  amount: 10000,
  status: 'PENDING',
  orderDate: new Date().toISOString().slice(0, 10),
  remark: ''
})

const rules: FormRules = {
  orderNo: [{ required: true, message: '请输入订单编号', trigger: 'blur' }],
  customerName: [{ required: true, message: '请输入客户名称', trigger: 'blur' }],
  region: [{ required: true, message: '请选择所属大区', trigger: 'change' }],
  amount: [{ required: true, message: '请输入订单金额', trigger: 'blur' }],
  status: [{ required: true, message: '请选择订单状态', trigger: 'change' }],
  orderDate: [{ required: true, message: '请选择下单日期', trigger: 'change' }]
}

/** 根据字典值翻译中文展示标签 */
function dictLabel(list: SysDictData[], val: string) {
  return list.find((item) => item.itemValue === val)?.label || val
}

/** 分页加载订单列表数据 */
async function loadData() {
  loading.value = true
  try {
    const res = await sampleOrderApi.list({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      status: query.status || undefined,
      region: query.region || undefined
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

/** 执行查询并回到第一页 */
function handleSearch() {
  query.page = DEFAULT_PAGE
  loadData()
}

/** 重置筛选条件并重新加载 */
function handleReset() {
  query.keyword = ''
  query.region = ''
  query.status = ''
  handleSearch()
}

/** 打开新增订单弹窗 */
function openCreate() {
  editingId.value = null
  Object.assign(form, {
    orderNo: `ORD-${Date.now().toString().slice(-6)}`,
    customerName: '',
    region: regionDict.value[0]?.itemValue || 'EAST',
    amount: 10000,
    status: 'PENDING',
    orderDate: new Date().toISOString().slice(0, 10),
    remark: ''
  })
  dialogVisible.value = true
}

/** 打开编辑订单弹窗并回填选中行数据 */
function openEdit(row: SampleOrder) {
  editingId.value = row.id
  Object.assign(form, {
    orderNo: row.orderNo,
    customerName: row.customerName,
    region: row.region,
    amount: row.amount,
    status: row.status,
    orderDate: row.orderDate,
    remark: row.remark || ''
  })
  dialogVisible.value = true
}

/** 校验表单并提交新增或更新订单请求（保持当前分页页码） */
async function saveOrder() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    if (editingId.value) {
      await sampleOrderApi.update(editingId.value, { ...form })
    } else {
      await sampleOrderApi.create({ ...form })
    }
    uiNotify.success('保存成功')
    dialogVisible.value = false
    await loadData()
  } finally {
    saving.value = false
  }
}

/** 删除指定订单 */
async function handleDelete(id: number) {
  await sampleOrderApi.remove(id)
  uiNotify.success('已删除')
  await loadData()
}

/** 打开批量导入 Excel 弹窗 */
function openImportDialog() {
  importResult.value = null
  importVisible.value = true
}

/** 下载示例订单导入模板 */
async function handleDownloadTemplate() {
  downloadingTpl.value = true
  try {
    await sampleOrderApi.downloadTemplate()
  } finally {
    downloadingTpl.value = false
  }
}

/** 上传并解析示例订单 Excel */
async function handleImportUpload(options: UploadRequestOptions) {
  importing.value = true
  try {
    const res = await sampleOrderApi.importExcel(options.file)
    importResult.value = res
    if (res.successCount > 0) {
      uiNotify.success(`成功导入 ${res.successCount} 条订单`)
      query.page = DEFAULT_PAGE
      await loadData()
    } else {
      uiNotify.warn('本次导入无成功记录，请查看失败原因')
    }
  } catch {
    return
  } finally {
    importing.value = false
  }
}

/** 按当前筛选条件导出 Excel */
async function handleExport() {
  exporting.value = true
  try {
    await sampleOrderApi.exportExcel({
      keyword: query.keyword || undefined,
      status: query.status || undefined,
      region: query.region || undefined
    })
  } finally {
    exporting.value = false
  }
}

onMounted(async () => {
  const [regions, statuses] = await Promise.all([
    systemApi.listDictItems('biz_region'),
    systemApi.listDictItems('biz_order_status')
  ])
  regionDict.value = regions
  statusDict.value = statuses
  await loadData()
})
</script>
