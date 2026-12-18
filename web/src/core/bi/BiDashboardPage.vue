<template>
  <DashboardRenderer :key="dashboardCode" :dashboard-code="dashboardCode" />
</template>

<script setup lang="ts">
/**
 * 声明式 BI 看板动态路由外壳页：从当前路由元信息或 URL 末段解析看板编码并交由 DashboardRenderer 渲染。
 */
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import DashboardRenderer from './DashboardRenderer.vue'

const route = useRoute()

/** 解析当前激活的看板编码 */
const dashboardCode = computed(() => {
  const fromMeta = route.meta.dashboardCode as string | undefined
  if (fromMeta) return fromMeta
  return route.path.split('/').filter(Boolean).pop() || 'sales_overview'
})
</script>
