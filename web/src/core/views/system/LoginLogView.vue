<template>
  <div class="page-card">
    <div class="section-title">
      <el-icon><Search /></el-icon>
      <span>查询条件</span>
    </div>
    <el-form :inline="true" :model="query" class="filter-bar">
      <el-form-item label="日志关键字">
        <el-input
          v-model="query.keyword"
          placeholder="请输入用户名、IP、终端或结果说明"
          clearable
          style="width: 240px"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="事件类型">
        <el-select v-model="query.eventType" placeholder="请选择事件类型" clearable style="width: 145px">
          <el-option v-for="item in eventOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="认证状态">
        <el-select v-model="query.status" placeholder="请选择认证状态" clearable style="width: 145px">
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="日期范围">
        <el-date-picker
          v-model="query.dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          range-separator="至"
          style="width: 240px"
        />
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
    <el-table :data="rows" v-loading="loading" row-key="id" border stripe>
      <el-table-column prop="id" label="ID" width="75" align="center" />
      <el-table-column prop="username" label="用户名" width="120" align="left">
        <template #default="{ row }">{{ row.username || '-' }}</template>
      </el-table-column>
      <el-table-column label="事件类型" width="105" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="eventTagType(row.eventType)" effect="plain">
            {{ eventLabel(row.eventType) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="认证状态" width="105" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="statusTagType(row.status)" effect="light">
            {{ statusLabel(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="ipAddress" label="登录 IP" width="135" align="center">
        <template #default="{ row }">{{ row.ipAddress || '-' }}</template>
      </el-table-column>
      <el-table-column prop="os" label="操作系统" width="110" align="center">
        <template #default="{ row }">{{ row.os || '-' }}</template>
      </el-table-column>
      <el-table-column prop="browser" label="浏览器" width="110" align="center">
        <template #default="{ row }">{{ row.browser || '-' }}</template>
      </el-table-column>
      <el-table-column prop="message" label="结果说明" min-width="200" align="left" show-overflow-tooltip>
        <template #default="{ row }">{{ row.message || '-' }}</template>
      </el-table-column>
      <el-table-column prop="createdAt" label="发生时间" :width="DATETIME_COL_WIDTH" align="center" />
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
  </div>
</template>

<script setup lang="ts">
/**
 * 系统登录与会话安全日志页面：按时间倒序分页检索登录成功、失败、锁定拦截、主动退出与强制下线记录。
 */
import { onMounted, reactive, ref } from 'vue'
import { systemApi, type SysLoginLog } from '../../api/system'
import {
  DATETIME_COL_WIDTH,
  DEFAULT_PAGE,
  DEFAULT_PAGE_SIZE,
  PAGE_SIZE_OPTIONS,
  PAGINATION_LAYOUT
} from '../../constants/ui'

const eventOptions = [
  { value: 'LOGIN', label: '登录' },
  { value: 'LOGOUT', label: '主动退出' },
  { value: 'KICKOUT', label: '强制下线' }
]

const statusOptions = [
  { value: 'SUCCESS', label: '成功' },
  { value: 'FAILURE', label: '失败' },
  { value: 'LOCKED', label: '锁定拦截' }
]

const loading = ref(false)
const rows = ref<SysLoginLog[]>([])
const total = ref(0)
const query = reactive<{
  page: number
  size: number
  keyword: string
  eventType: string
  status: string
  dateRange: [string, string] | null
}>({
  page: DEFAULT_PAGE,
  size: DEFAULT_PAGE_SIZE,
  keyword: '',
  eventType: '',
  status: '',
  dateRange: null
})

/** 获取事件类型中文标签 */
function eventLabel(type: string): string {
  return eventOptions.find((i) => i.value === type)?.label || type || '-'
}

/** 获取事件类型标签样式 */
function eventTagType(type: string): 'primary' | 'warning' | 'info' {
  if (type === 'KICKOUT') return 'warning'
  if (type === 'LOGOUT') return 'info'
  return 'primary'
}

/** 获取认证状态中文标签 */
function statusLabel(status: string): string {
  return statusOptions.find((i) => i.value === status)?.label || status || '-'
}

/** 获取认证状态标签样式 */
function statusTagType(status: string): 'success' | 'danger' | 'warning' {
  if (status === 'SUCCESS') return 'success'
  if (status === 'LOCKED') return 'warning'
  return 'danger'
}

/** 分页加载登录安全日志列表 */
async function loadData() {
  loading.value = true
  try {
    const res = await systemApi.listLoginLogs({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      eventType: query.eventType || undefined,
      status: query.status || undefined,
      startDate: query.dateRange?.[0] || undefined,
      endDate: query.dateRange?.[1] || undefined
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
  query.eventType = ''
  query.status = ''
  query.dateRange = null
  handleSearch()
}

onMounted(loadData)
</script>
