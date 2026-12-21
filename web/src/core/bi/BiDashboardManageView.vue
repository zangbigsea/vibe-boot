<template>
  <div class="page-card">
    <el-alert
      type="info"
      show-icon
      :closable="false"
      title="三栏 12 栅格可视化看板设计器、图表下钻、深色大屏主题与版本发布回滚将在阶段三上线，已发布看板可直接点击下方「查看」预览。"
      style="margin-bottom: 16px"
    />

    <div class="section-title">
      <el-icon><List /></el-icon>
      <span>数据列表</span>
    </div>

    <el-table :data="rows" v-loading="loading" border stripe>
      <el-table-column prop="code" label="看板编码" width="180" align="left" show-overflow-tooltip />
      <el-table-column prop="title" label="看板标题" min-width="200" align="left" show-overflow-tooltip />
      <el-table-column label="主题" width="110" align="center">
        <template #default="{ row }">
          {{ row.theme === 'DARK' ? '深色大屏' : '浅色标准' }}
        </template>
      </el-table-column>
      <el-table-column label="发布版本" width="100" align="center">
        <template #default="{ row }">
          {{ row.currentVersion > 0 ? `v${row.currentVersion}` : '-' }}
        </template>
      </el-table-column>
      <el-table-column label="发布状态" width="110" align="center">
        <template #default="{ row }">
          <span class="status-dot-wrap">
            <span class="status-dot" :class="row.status === 'PUBLISHED' ? 'status-dot--active' : 'status-dot--inactive'" />
            <span>{{ statusLabel(row.status) }}</span>
          </span>
        </template>
      </el-table-column>
      <el-table-column prop="updatedAt" label="更新时间" :width="DATETIME_COL_WIDTH" align="center" />
      <el-table-column label="操作" :width="ACTION_COL_WIDTH_SINGLE" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'PUBLISHED'"
            size="small"
            type="primary"
            link
            icon="View"
            @click="router.push(`/bi/view/${row.code}`)"
          >
            查看
          </el-button>
          <span v-else>-</span>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup lang="ts">
/**
 * 低代码 BI 看板管理入口页（阶段一展示已入库看板清单并支持预览已发布看板，阶段三将接入三栏可视化设计器）。
 */
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ACTION_COL_WIDTH_SINGLE, DATETIME_COL_WIDTH } from '@/core/constants/ui'
import { biApi, type DashboardManageVO } from './api'

const router = useRouter()
const loading = ref(false)
const rows = ref<DashboardManageVO[]>([])

function statusLabel(status: string) {
  if (status === 'PUBLISHED') return '已发布'
  if (status === 'OFFLINE') return '已下线'
  return '草稿'
}

onMounted(async () => {
  loading.value = true
  try {
    rows.value = await biApi.listManageDashboards()
  } finally {
    loading.value = false
  }
})
</script>
