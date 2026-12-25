<template>
  <div class="page-card">
    <div class="section-title">
      <el-icon><Search /></el-icon>
      <span>查询条件</span>
    </div>
    <el-form :inline="true" :model="query" class="filter-bar">
      <el-form-item label="会话关键字">
        <el-input
          v-model="query.keyword"
          placeholder="请输入用户名、昵称、部门、IP 或终端"
          clearable
          style="width: 280px"
          @keyup.enter="handleSearch"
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
    <div class="toolbar-bar">
      <el-button size="small" icon="Refresh" :loading="loading" @click="loadData">刷新列表</el-button>
      <el-tag size="small" type="primary" effect="light" style="margin-left: 8px">
        当前在线 {{ total }} 个会话
      </el-tag>
    </div>

    <el-table :data="rows" v-loading="loading" row-key="sessionId" border stripe>
      <el-table-column prop="username" label="用户名" min-width="140" align="left">
        <template #default="{ row }">
          <span>{{ row.username || '-' }}</span>
          <el-tag v-if="row.currentSession" size="small" type="success" effect="light" style="margin-left: 6px">
            当前会话
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="nickname" label="昵称" min-width="110" align="left">
        <template #default="{ row }">{{ row.nickname || '-' }}</template>
      </el-table-column>
      <el-table-column prop="deptName" label="所属部门" min-width="130" align="left" show-overflow-tooltip>
        <template #default="{ row }">{{ row.deptName || '-' }}</template>
      </el-table-column>
      <el-table-column prop="ipAddress" label="登录 IP" width="135" align="center">
        <template #default="{ row }">{{ row.ipAddress || '-' }}</template>
      </el-table-column>
      <el-table-column label="终端环境" min-width="150" align="left" show-overflow-tooltip>
        <template #default="{ row }">{{ row.os || '-' }} / {{ row.browser || '-' }}</template>
      </el-table-column>
      <el-table-column label="令牌摘要" width="160" align="center">
        <template #default="{ row }">
          <code class="token-masked-code">{{ row.tokenMasked || '-' }}</code>
        </template>
      </el-table-column>
      <el-table-column prop="loginTime" label="登录时间" :width="DATETIME_COL_WIDTH" align="center" />
      <el-table-column label="剩余有效期" width="125" align="right">
        <template #default="{ row }">{{ formatTimeout(row.timeoutSeconds) }}</template>
      </el-table-column>
      <el-table-column label="操作" :width="ACTION_COL_WIDTH_SINGLE" align="center" fixed="right">
        <template #default="{ row }">
          <el-button v-if="row.currentSession" size="small" link disabled>当前会话</el-button>
          <el-popconfirm
            v-else
            title="确定强制下线该登录会话？"
            @confirm="handleKickout(row.sessionId)"
          >
            <template #reference>
              <el-button
                v-perm="'system:session:kickout'"
                size="small"
                link
                type="danger"
                icon="SwitchButton"
                :loading="kickingId === row.sessionId"
              >
                强制下线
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
  </div>
</template>

<script setup lang="ts">
/**
 * 在线会话监控页面：展示当前活跃登录会话的脱敏信息，支持按关键字筛选及管理员强制下线。
 */
import { onMounted, reactive, ref } from 'vue'
import { systemApi, type SysOnlineSession } from '../../api/system'
import { uiNotify } from '../../utils/notify'
import {
  ACTION_COL_WIDTH_SINGLE,
  DATETIME_COL_WIDTH,
  DEFAULT_PAGE,
  DEFAULT_PAGE_SIZE,
  PAGE_SIZE_OPTIONS,
  PAGINATION_LAYOUT
} from '../../constants/ui'

const loading = ref(false)
const kickingId = ref<string | null>(null)
const rows = ref<SysOnlineSession[]>([])
const total = ref(0)
const query = reactive({ page: DEFAULT_PAGE, size: DEFAULT_PAGE_SIZE, keyword: '' })

/** 将剩余秒数格式化为可读中文时长 */
function formatTimeout(seconds: number): string {
  if (seconds === -1) return '长期有效'
  if (!seconds || seconds <= 0) return '即将过期'
  const hours = Math.floor(seconds / 3600)
  const minutes = Math.floor((seconds % 3600) / 60)
  if (hours > 0) {
    return `${hours}小时${minutes}分`
  }
  if (minutes > 0) {
    return `${minutes}分${seconds % 60}秒`
  }
  return `${seconds}秒`
}

/** 分页加载在线会话列表 */
async function loadData() {
  loading.value = true
  try {
    const res = await systemApi.listOnlineSessions({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined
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
  handleSearch()
}

/** 强制下线指定在线会话 */
async function handleKickout(sessionId: string) {
  kickingId.value = sessionId
  try {
    await systemApi.kickoutSession(sessionId)
    uiNotify.success('已强制下线该会话')
    await loadData()
  } finally {
    kickingId.value = null
  }
}

onMounted(loadData)
</script>

<style scoped>
.token-masked-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12px;
  color: #475569;
  background: #f1f5f9;
  padding: 2px 6px;
  border-radius: 4px;
}
</style>
