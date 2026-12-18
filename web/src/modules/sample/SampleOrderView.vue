<template>
  <div class="page-card">
    <div class="filter-bar">
      <el-input
        v-model="query.keyword"
        placeholder="订单编号 / 客户名称"
        clearable
        style="width: 220px"
        @keyup.enter="loadData"
      />
      <el-select v-model="query.region" placeholder="大区" clearable style="width: 130px">
        <el-option v-for="d in regionDict" :key="d.itemValue" :label="d.label" :value="d.itemValue" />
      </el-select>
      <el-select v-model="query.status" placeholder="订单状态" clearable style="width: 140px">
        <el-option v-for="d in statusDict" :key="d.itemValue" :label="d.label" :value="d.itemValue" />
      </el-select>
      <el-button type="primary" @click="loadData">查询</el-button>
      <el-button v-perm="'sample:order:create'" type="success" @click="openCreate">
        新增订单
      </el-button>
    </div>

    <el-table :data="rows" v-loading="loading" border stripe>
      <el-table-column prop="orderNo" label="订单编号" width="150" />
      <el-table-column prop="customerName" label="客户名称" min-width="180" />
      <el-table-column label="所属大区" width="100">
        <template #default="{ row }">
          {{ dictLabel(regionDict, row.region) }}
        </template>
      </el-table-column>
      <el-table-column label="订单金额" width="140" align="right">
        <template #default="{ row }">
          ¥{{ Number(row.amount).toLocaleString('zh-CN', { minimumFractionDigits: 2 }) }}
        </template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag :type="dictTag(statusDict, row.status)" size="small">
            {{ dictLabel(statusDict, row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="orderDate" label="下单日期" width="120" />
      <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'sample:order:update'" link type="primary" @click="openEdit(row)">
            编辑
          </el-button>
          <el-popconfirm title="确定删除该订单？" @confirm="handleDelete(row.id)">
            <template #reference>
              <el-button v-perm="'sample:order:delete'" link type="danger">删除</el-button>
            </template>
          </el-popconfirm>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :total="total"
        layout="total, prev, pager, next"
        @current-change="loadData"
      />
    </div>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑订单' : '新增订单'" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="订单编号" prop="orderNo">
          <el-input v-model="form.orderNo" :disabled="Boolean(editingId)" placeholder="如 ORD-2026-010" />
        </el-form-item>
        <el-form-item label="客户名称" prop="customerName">
          <el-input v-model="form.customerName" />
        </el-form-item>
        <el-form-item label="所属大区" prop="region">
          <el-select v-model="form.region" style="width: 100%">
            <el-option v-for="d in regionDict" :key="d.itemValue" :label="d.label" :value="d.itemValue" />
          </el-select>
        </el-form-item>
        <el-form-item label="订单金额" prop="amount">
          <el-input-number v-model="form.amount" :min="0.01" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="订单状态" prop="status">
          <el-select v-model="form.status" style="width: 100%">
            <el-option v-for="d in statusDict" :key="d.itemValue" :label="d.label" :value="d.itemValue" />
          </el-select>
        </el-form-item>
        <el-form-item label="下单日期" prop="orderDate">
          <el-date-picker
            v-model="form.orderDate"
            type="date"
            value-format="YYYY-MM-DD"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveOrder">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
/**
 * 示例销售订单管理页面（黄金业务模块前端范例）：
 * 演示字典翻译回显、多条件分页查询、表单校验弹窗与 v-perm 按钮权限控制。
 */
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { systemApi, type SysDictData } from '@/core/api/system'
import { sampleOrderApi, type SampleOrder } from './api'

const loading = ref(false)
const saving = ref(false)
const rows = ref<SampleOrder[]>([])
const total = ref(0)
const regionDict = ref<SysDictData[]>([])
const statusDict = ref<SysDictData[]>([])

const query = reactive({ page: 1, size: 10, keyword: '', status: '', region: '' })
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
  region: [{ required: true, message: '请选择大区', trigger: 'change' }],
  amount: [{ required: true, message: '请输入金额', trigger: 'blur' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }],
  orderDate: [{ required: true, message: '请选择下单日期', trigger: 'change' }]
}

type TagType = 'primary' | 'success' | 'warning' | 'danger' | 'info'

/** 根据字典值翻译中文展示标签 */
function dictLabel(list: SysDictData[], val: string) {
  return list.find((item) => item.itemValue === val)?.label || val
}

/** 根据字典配置获取 Tag 颜色样式 */
function dictTag(list: SysDictData[], val: string): TagType {
  const t = list.find((item) => item.itemValue === val)?.tagType
  if (t === 'primary' || t === 'success' || t === 'warning' || t === 'danger' || t === 'info') {
    return t
  }
  return 'info'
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

/** 校验表单并提交新增或更新订单请求 */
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
    ElMessage.success('保存成功')
    dialogVisible.value = false
    await loadData()
  } finally {
    saving.value = false
  }
}

/** 删除指定订单 */
async function handleDelete(id: number) {
  await sampleOrderApi.remove(id)
  ElMessage.success('已删除')
  await loadData()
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
