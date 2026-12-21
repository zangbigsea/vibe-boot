<template>
  <ReportRenderer :key="reportCode" :report-code="reportCode" :initial-filters="initialFilters" />
</template>

<script setup lang="ts">
/**
 * 低代码 BI 独立报表动态路由外壳页：
 * 从路由元数据或 URL 路径提取报表编码，并透传 URL Query 中的下钻初始筛选参数至 ReportRenderer。
 */
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import ReportRenderer from './ReportRenderer.vue'

const route = useRoute()

const reportCode = computed(() => {
  const fromMeta = route.meta.reportCode as string | undefined
  if (fromMeta) return fromMeta
  const fromParam = route.params.code as string | undefined
  if (fromParam) return fromParam
  return route.path.split('/').filter(Boolean).pop() || ''
})

/** 将 URL Query 转换为初始筛选参数（支持看板下钻带参跳转） */
const initialFilters = computed(() => {
  const result: Record<string, unknown> = {}
  for (const [k, v] of Object.entries(route.query)) {
    if (v !== undefined && v !== null && v !== '') {
      if (typeof v === 'string' && v.includes(',')) {
        result[k] = v.split(',')
      } else {
        result[k] = v
      }
    }
  }
  return result
})
</script>
