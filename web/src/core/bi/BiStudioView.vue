<template>
  <el-row :gutter="16">
    <el-col :xs="24" :lg="15">
      <div class="page-card">
        <div class="filter-bar" style="justify-content: space-between">
          <div style="display: flex; align-items: center; gap: 12px">
            <strong>声明式 BI 配置校验台</strong>
            <el-radio-group v-model="configType" size="small" @change="loadSample">
              <el-radio-button value="dashboard">看板 JSON (*.dashboard.json)</el-radio-button>
              <el-radio-button value="dataset">数据集 YAML (*.dataset.yml)</el-radio-button>
            </el-radio-group>
          </div>
          <el-button type="primary" :loading="validating" @click="handleValidate">
            立即校验 Schema
          </el-button>
        </div>

        <el-input
          v-model="content"
          type="textarea"
          :rows="20"
          placeholder="粘贴 AI 生成的 dashboard.json 或 dataset.yml 配置进行合法性校验..."
          style="font-family: Consolas, monospace; font-size: 13px"
        />
      </div>
    </el-col>

    <el-col :xs="24" :lg="9">
      <div class="page-card" style="margin-bottom: 16px">
        <strong style="display: block; margin-bottom: 12px">校验结果</strong>
        <el-empty v-if="!result" description="点击左侧“立即校验 Schema”检查配置合法性" :image-size="64" />
        <template v-else>
          <el-alert
            :type="result.valid ? 'success' : 'error'"
            :title="result.valid ? `校验通过：${result.title || result.code}` : '校验未通过，请根据下方提示修正'"
            show-icon
            :closable="false"
            style="margin-bottom: 12px"
          />
          <ul v-if="result.errors?.length" class="err-list">
            <li v-for="(err, idx) in result.errors" :key="idx">{{ err }}</li>
          </ul>
        </template>
      </div>

      <div class="page-card">
        <strong style="display: block; margin-bottom: 12px">已注册的声明式看板</strong>
        <el-table :data="dashboards" border size="small">
          <el-table-column prop="title" label="看板名称" />
          <el-table-column prop="code" label="编码" width="130" />
          <el-table-column label="操作" width="80">
            <template #default="{ row }">
              <el-button link type="primary" @click="router.push(`/bi/view/${row.code}`)">
                打开
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-col>
  </el-row>
</template>

<script setup lang="ts">
/**
 * BI 配置校验台页面：供非专业人员或开发者粘贴 AI 生成的看板 JSON / 数据集 YAML 并实时校验 Schema 与字段引用。
 */
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { biApi, type DashboardSummary, type ValidationResult } from './api'

const router = useRouter()
const configType = ref<'dashboard' | 'dataset'>('dashboard')
const content = ref('')
const validating = ref(false)
const result = ref<ValidationResult | null>(null)
const dashboards = ref<DashboardSummary[]>([])

const sampleDashboard = JSON.stringify(
  {
    code: 'custom_sales_demo',
    title: '自定义销售简报',
    permission: 'bi:sales:view',
    widgets: [
      {
        id: 'kpi_total',
        type: 'kpi',
        title: '累计销售额',
        grid: { colSpan: 4 },
        dataset: 'sales_summary',
        metric: 'total_amount'
      }
    ]
  },
  null,
  2
)

const sampleDataset = `code: custom_dataset_demo
name: 示例自定义数据集
permission: bi:sales:view
source:
  type: table
  table: biz_sample_order
dimensions:
  - field: region
    label: 大区
metrics:
  - field: total_amount
    agg: SUM
    column: amount
    label: 销售额
    format: currency_cny`

/** 切换配置类型时自动填充参考模板 */
function loadSample() {
  result.value = null
  content.value = configType.value === 'dashboard' ? sampleDashboard : sampleDataset
}

/** 提交配置文本至后端执行 JSON Schema 与数据集引用校验 */
async function handleValidate() {
  validating.value = true
  try {
    result.value = await biApi.validateConfig(configType.value, content.value)
  } finally {
    validating.value = false
  }
}

onMounted(async () => {
  loadSample()
  dashboards.value = await biApi.listDashboards()
})
</script>

<style scoped>
.err-list {
  margin: 0;
  padding-left: 18px;
  color: #dc2626;
  font-size: 13px;
  line-height: 1.7;
}
</style>
