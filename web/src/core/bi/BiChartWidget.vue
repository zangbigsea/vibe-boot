<template>
  <div ref="chartRef" :style="{ width: '100%', height: height || '300px' }"></div>
</template>

<script setup lang="ts">
/**
 * 通用 ECharts BI 图表渲染组件：统一支持柱状图（bar）、折线图（line）与饼图（pie）。
 */
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { ChartResult, PieResult } from './api'

const props = defineProps<{
  type: 'bar' | 'line' | 'pie'
  chartData?: ChartResult
  pieData?: PieResult
  height?: string
}>()

const chartRef = ref<HTMLDivElement>()
let instance: echarts.ECharts | null = null

/** 根据组件类型和数据组装 ECharts Option 并刷新视图 */
function renderChart() {
  if (!instance) return

  if (props.type === 'pie') {
    const items = props.pieData?.items || []
    instance.setOption(
      {
        tooltip: { trigger: 'item', formatter: '{b}: {c} ({d}%)' },
        legend: { bottom: 0 },
        series: [
          {
            name: props.pieData?.metricLabel || '分布',
            type: 'pie',
            radius: ['42%', '70%'],
            center: ['50%', '45%'],
            itemStyle: { borderRadius: 6, borderColor: '#fff', borderWidth: 2 },
            data: items.map((i) => ({ name: i.name, value: Number(i.value) }))
          }
        ]
      },
      true
    )
    return
  }

  const categories = props.chartData?.categories || []
  const rawSeries = props.chartData?.series || []
  const colors = ['#3b82f6', '#10b981', '#f59e0b', '#6366f1']

  instance.setOption(
    {
      tooltip: { trigger: 'axis' },
      legend: { top: 0 },
      grid: { left: 50, right: 24, top: 36, bottom: 28, containLabel: true },
      xAxis: { type: 'category', data: categories },
      yAxis: { type: 'value' },
      series: rawSeries.map((s, idx) => ({
        name: s.label,
        type: props.type,
        smooth: props.type === 'line',
        barMaxWidth: 44,
        itemStyle: {
          color: colors[idx % colors.length],
          borderRadius: props.type === 'bar' ? [4, 4, 0, 0] : 0
        },
        data: s.data.map((v) => Number(v))
      }))
    },
    true
  )
}

/** 响应浏览器窗口大小变化自动重绘图表 */
function handleResize() {
  instance?.resize()
}

onMounted(() => {
  if (!chartRef.value) return
  instance = echarts.init(chartRef.value)
  renderChart()
  window.addEventListener('resize', handleResize)
})

watch(() => [props.type, props.chartData, props.pieData], renderChart, { deep: true })

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  instance?.dispose()
})
</script>
