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
          placeholder="请输入操作人、动作或请求路径"
          clearable
          style="width: 260px"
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
    <el-table :data="rows" v-loading="loading" border stripe>
      <el-table-column prop="id" label="ID" width="75" align="center" />
      <el-table-column prop="username" label="操作人" width="120" align="left" />
      <el-table-column prop="action" label="操作内容" min-width="150" align="left" />
      <el-table-column prop="httpMethod" label="方法" width="85" align="center" />
      <el-table-column prop="requestPath" label="请求路径" min-width="200" align="left" show-overflow-tooltip />
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 200 ? 'success' : 'danger'" size="small">
            {{ row.status }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="durationMs" label="耗时(ms)" width="95" align="right" />
      <el-table-column prop="createdAt" label="操作时间" :width="DATETIME_COL_WIDTH" align="center" />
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
 * 系统操作审计日志查看页面：按时间倒序分页检索用户操作日志（统一默认每页 10 条）。
 */
import { onMounted, reactive, ref } from 'vue'
import { systemApi, type SysAuditLog } from '../../api/system'
import {
  DATETIME_COL_WIDTH,
  DEFAULT_PAGE,
  DEFAULT_PAGE_SIZE,
  PAGE_SIZE_OPTIONS,
  PAGINATION_LAYOUT
} from '../../constants/ui'

const loading = ref(false)
const rows = ref<SysAuditLog[]>([])
const total = ref(0)
const query = reactive({ page: DEFAULT_PAGE, size: DEFAULT_PAGE_SIZE, keyword: '' })

/** 分页加载审计日志数据 */
async function loadData() {
  loading.value = true
  try {
    const res = await systemApi.listAuditLogs({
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

onMounted(loadData)
</script>
