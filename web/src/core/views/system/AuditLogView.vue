<template>
  <div class="page-card">
    <div class="filter-bar">
      <el-input
        v-model="query.keyword"
        placeholder="搜索操作人、动作或请求路径"
        clearable
        style="width: 260px"
        @keyup.enter="loadData"
      />
      <el-button type="primary" @click="loadData">查询</el-button>
    </div>

    <el-table :data="rows" v-loading="loading" border stripe>
      <el-table-column prop="id" label="ID" width="75" />
      <el-table-column prop="username" label="操作人" width="120" />
      <el-table-column prop="action" label="操作内容" min-width="150" />
      <el-table-column prop="httpMethod" label="方法" width="85" />
      <el-table-column prop="requestPath" label="请求路径" min-width="200" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 200 ? 'success' : 'danger'" size="small">
            {{ row.status }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="durationMs" label="耗时(ms)" width="95" />
      <el-table-column prop="createdAt" label="时间" width="180" />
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
  </div>
</template>

<script setup lang="ts">
/**
 * 系统操作审计日志查看页面：按时间倒序分页检索用户操作日志。
 */
import { onMounted, reactive, ref } from 'vue'
import { systemApi, type SysAuditLog } from '../../api/system'

const loading = ref(false)
const rows = ref<SysAuditLog[]>([])
const total = ref(0)
const query = reactive({ page: 1, size: 15, keyword: '' })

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

onMounted(loadData)
</script>
