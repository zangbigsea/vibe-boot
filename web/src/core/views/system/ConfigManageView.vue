<template>
  <div class="page-card">
    <div class="section-title">
      <el-icon><Search /></el-icon>
      <span>查询条件</span>
    </div>
    <el-form :inline="true" :model="query" class="filter-bar">
      <el-form-item label="参数关键字">
        <el-input
          v-model="query.keyword"
          placeholder="请输入键名、名称或说明"
          clearable
          style="width: 240px"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="参数分组">
        <el-select v-model="query.configGroup" placeholder="请选择参数分组" clearable style="width: 160px">
          <el-option v-for="g in groupOptions" :key="g.value" :label="g.label" :value="g.value" />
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
      <el-button v-perm="'system:config:create'" size="small" type="primary" icon="Plus" @click="openCreate">
        新增参数
      </el-button>
      <el-button
        v-perm="'system:config:update'"
        size="small"
        icon="Refresh"
        :loading="refreshing"
        @click="handleRefreshCache"
      >
        刷新缓存
      </el-button>
    </div>

    <el-table :data="rows" v-loading="loading" row-key="id" border stripe>
      <el-table-column prop="configName" label="参数名称" min-width="150" align="left" show-overflow-tooltip />
      <el-table-column prop="configKey" label="参数键名" min-width="190" align="left" show-overflow-tooltip>
        <template #default="{ row }">
          <code class="config-key-code">{{ row.configKey }}</code>
        </template>
      </el-table-column>
      <el-table-column label="参数值" min-width="160" align="left" show-overflow-tooltip>
        <template #default="{ row }">
          <el-tag
            v-if="row.valueType === 'BOOLEAN'"
            size="small"
            :type="row.configValue === 'true' ? 'success' : 'info'"
            effect="light"
          >
            {{ row.configValue === 'true' ? '开启 (true)' : '关闭 (false)' }}
          </el-tag>
          <span v-else>{{ row.configValue || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="类型" width="90" align="center">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ typeLabel(row.valueType) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="分组" width="105" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="groupTagType(row.configGroup)" effect="plain">
            {{ groupLabel(row.configGroup) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="公开" width="75" align="center">
        <template #default="{ row }">{{ row.isPublic ? '是' : '否' }}</template>
      </el-table-column>
      <el-table-column label="属性" width="80" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="row.builtIn ? 'warning' : 'info'" effect="plain">
            {{ row.builtIn ? '内置' : '自定义' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="updatedAt" label="更新时间" :width="DATETIME_COL_WIDTH" align="center" />
      <el-table-column label="操作" :width="ACTION_COL_WIDTH_DOUBLE" align="center" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'system:config:update'" size="small" link type="primary" icon="Edit" @click="openEdit(row)">
            编辑
          </el-button>
          <el-popconfirm
            v-if="!row.builtIn"
            title="确定删除该自定义参数？"
            @confirm="handleDelete(row.id)"
          >
            <template #reference>
              <el-button v-perm="'system:config:delete'" size="small" link type="danger" icon="Delete">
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
      :title="editingId ? '编辑系统参数' : '新增系统参数'"
      width="620px"
      :close-on-press-escape="true"
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-width="92px"
        label-position="left"
        require-asterisk-position="right"
      >
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="参数键名" prop="configKey">
              <el-input
                v-model="form.configKey"
                :readonly="Boolean(editingId)"
                placeholder="如 biz.export.limit"
                maxlength="100"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="参数名称" prop="configName">
              <el-input v-model="form.configName" placeholder="请输入参数中文名称" maxlength="100" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="值类型" prop="valueType">
              <el-select
                v-model="form.valueType"
                :disabled="editingBuiltIn"
                style="width: 100%"
                @change="handleValueTypeChange"
              >
                <el-option v-for="t in typeOptions" :key="t.value" :label="t.label" :value="t.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="参数分组" prop="configGroup">
              <el-select v-model="form.configGroup" :disabled="editingBuiltIn" style="width: 100%">
                <el-option v-for="g in groupOptions" :key="g.value" :label="g.label" :value="g.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="参数值" prop="configValue">
              <el-switch
                v-if="form.valueType === 'BOOLEAN'"
                v-model="boolVal"
                active-text="开启 (true)"
                inactive-text="关闭 (false)"
                @change="(v: string | number | boolean) => (form.configValue = v ? 'true' : 'false')"
              />
              <el-input-number
                v-else-if="form.valueType === 'NUMBER'"
                v-model="numVal"
                style="width: 220px"
                @change="(v: number | undefined) => (form.configValue = v !== undefined ? String(v) : '')"
              />
              <el-input
                v-else-if="form.valueType === 'JSON'"
                v-model="form.configValue"
                type="textarea"
                :rows="4"
                placeholder='请输入合法 JSON，如 {"enabled": true}'
              />
              <el-input v-else v-model="form.configValue" placeholder="请输入参数值" maxlength="2000" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="公开可读">
              <el-switch
                v-model="form.isPublic"
                :disabled="editingBuiltIn"
                active-text="允许匿名读取"
                inactive-text="仅登录可见"
              />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="参数说明">
              <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="请输入参数用途与取值说明" maxlength="255" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">关闭</el-button>
        <el-button type="primary" :loading="saving" @click="saveConfig">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
/**
 * 系统参数配置管理页面：
 * 支持动态维护站点名称/副标题、登录安全策略与自定义业务参数，并联动 Caffeine 缓存与公开站点状态实时刷新。
 */
import { nextTick, onMounted, reactive, ref } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import { systemApi, type SysConfig } from '../../api/system'
import {
  ACTION_COL_WIDTH_DOUBLE,
  DATETIME_COL_WIDTH,
  DEFAULT_PAGE,
  DEFAULT_PAGE_SIZE,
  PAGE_SIZE_OPTIONS,
  PAGINATION_LAYOUT
} from '../../constants/ui'
import { useSiteStore } from '../../stores/site'
import { uiNotify } from '../../utils/notify'

const typeOptions = [
  { label: '字符串', value: 'STRING' },
  { label: '数字', value: 'NUMBER' },
  { label: '布尔开关', value: 'BOOLEAN' },
  { label: 'JSON', value: 'JSON' }
]

const groupOptions = [
  { label: '站点配置', value: 'SITE' },
  { label: '安全策略', value: 'SECURITY' },
  { label: '业务参数', value: 'BUSINESS' }
]

const siteStore = useSiteStore()
const loading = ref(false)
const saving = ref(false)
const refreshing = ref(false)
const rows = ref<SysConfig[]>([])
const total = ref(0)

const query = reactive({
  page: DEFAULT_PAGE,
  size: DEFAULT_PAGE_SIZE,
  keyword: '',
  configGroup: ''
})

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const editingBuiltIn = ref(false)
const formRef = ref<FormInstance>()
const boolVal = ref(false)
const numVal = ref<number | undefined>(0)

const form = reactive({
  configKey: '',
  configName: '',
  configValue: '',
  valueType: 'STRING',
  configGroup: 'BUSINESS',
  isPublic: false,
  remark: ''
})

const rules: FormRules = {
  configKey: [
    { required: true, whitespace: true, message: '请输入参数键名', trigger: 'blur' },
    {
      pattern: /^[a-z][a-z0-9._-]{1,99}$/,
      message: '须以小写字母开头，仅允许小写字母、数字及 . _ -',
      trigger: 'blur'
    }
  ],
  configName: [{ required: true, whitespace: true, message: '请输入参数名称', trigger: 'blur' }],
  configValue: [{ required: true, message: '请输入参数值', trigger: 'blur' }]
}

/** 翻译值类型中文标签 */
function typeLabel(t: string): string {
  return typeOptions.find((o) => o.value === t)?.label || t
}

/** 翻译分组中文标签 */
function groupLabel(g: string): string {
  return groupOptions.find((o) => o.value === g)?.label || g
}

/** 分组标签颜色样式 */
function groupTagType(g: string): 'primary' | 'danger' | 'info' {
  if (g === 'SITE') return 'primary'
  if (g === 'SECURITY') return 'danger'
  return 'info'
}

/** 切换值类型时重置对应控件值 */
function handleValueTypeChange(newType: string) {
  if (newType === 'BOOLEAN') {
    boolVal.value = form.configValue === 'true'
    form.configValue = boolVal.value ? 'true' : 'false'
  } else if (newType === 'NUMBER') {
    const parsed = Number(form.configValue)
    numVal.value = Number.isNaN(parsed) ? 0 : parsed
    form.configValue = String(numVal.value)
  }
}

/** 分页查询系统参数列表 */
async function loadData() {
  loading.value = true
  try {
    const res = await systemApi.listConfigs({
      page: query.page,
      size: query.size,
      keyword: query.keyword.trim() || undefined,
      configGroup: query.configGroup || undefined
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

/** 触发检索并回到第一页 */
function handleSearch() {
  query.page = DEFAULT_PAGE
  loadData()
}

/** 重置筛选条件 */
function handleReset() {
  query.keyword = ''
  query.configGroup = ''
  handleSearch()
}

/** 打开新增系统参数弹窗 */
async function openCreate() {
  editingId.value = null
  editingBuiltIn.value = false
  Object.assign(form, {
    configKey: '',
    configName: '',
    configValue: '',
    valueType: 'STRING',
    configGroup: 'BUSINESS',
    isPublic: false,
    remark: ''
  })
  boolVal.value = false
  numVal.value = 0
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
}

/** 打开编辑系统参数弹窗 */
async function openEdit(row: SysConfig) {
  editingId.value = row.id
  editingBuiltIn.value = row.builtIn
  Object.assign(form, {
    configKey: row.configKey,
    configName: row.configName,
    configValue: row.configValue,
    valueType: row.valueType,
    configGroup: row.configGroup,
    isPublic: row.isPublic,
    remark: row.remark || ''
  })
  boolVal.value = row.configValue === 'true'
  numVal.value = Number.isNaN(Number(row.configValue)) ? 0 : Number(row.configValue)
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
}

/** 保存新增或更新系统参数 */
async function saveConfig() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    const payload = {
      configKey: form.configKey.trim(),
      configName: form.configName.trim(),
      configValue: String(form.configValue),
      valueType: form.valueType,
      configGroup: form.configGroup,
      isPublic: form.isPublic,
      remark: form.remark.trim() || undefined
    }
    if (editingId.value) {
      await systemApi.updateConfig(editingId.value, payload)
    } else {
      await systemApi.createConfig(payload)
    }
    uiNotify.success('保存成功，配置已实时生效')
    dialogVisible.value = false
    await loadData()
    if (form.isPublic || form.configGroup === 'SITE') {
      await siteStore.refresh()
    }
  } catch {
    return
  } finally {
    saving.value = false
  }
}

/** 删除自定义系统参数 */
async function handleDelete(id: number) {
  try {
    await systemApi.deleteConfig(id)
    uiNotify.success('已删除')
    await loadData()
  } catch {
    return
  }
}

/** 手动刷新服务端参数缓存 */
async function handleRefreshCache() {
  refreshing.value = true
  try {
    await systemApi.refreshConfigCache()
    await siteStore.refresh()
    uiNotify.success('系统参数缓存已刷新')
  } catch {
    return
  } finally {
    refreshing.value = false
  }
}

onMounted(loadData)
</script>

<style scoped>
.config-key-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12.5px;
  color: #0f172a;
  background: #f1f5f9;
  padding: 2px 6px;
  border-radius: 4px;
}
</style>
