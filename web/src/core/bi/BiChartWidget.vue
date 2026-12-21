<template>
  <div ref="chartRef" :style="{ width: '100%', height: height || '300px' }"></div>
</template>

<script setup lang="ts">
/**
 * 通用 ECharts BI 图表渲染组件：
 * 统一支持柱状/堆叠/条形图（bar）、折线/平滑/面积图（line）、饼图/环形图（pie）、
 * 漏斗图（funnel）与仪表盘（gauge），支持浅色/深色大屏主题、点击联动事件与容器自适应缩放。
 */
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { ChartResult, ChartStyleConfig, KpiResult, PieResult } from './api'

const props = defineProps<{
  type: 'bar' | 'line' | 'pie' | 'funnel' | 'gauge'
  chartData?: ChartResult
  pieData?: PieResult
  kpiData?: KpiResult
  targetValue?: number
  chartStyle?: ChartStyleConfig
  theme?: 'LIGHT' | 'DARK'
  height?: string
}>()

const emit = defineEmits<{
  (e: 'point-click', payload: { name: string; rawValue: string; value: unknown }): void
}>()

const chartRef = ref<HTMLDivElement>()
let instance: echarts.ECharts | null = null
let resizeObserver: ResizeObserver | null = null

/** 根据组件类型、主题与样式选项组装 ECharts Option 并刷新视图 */
function renderChart() {
  if (!instance) return

  const isDark = props.theme === 'DARK'
  const textColor = isDark ? '#cbd5e1' : '#334155'
  const subTextColor = isDark ? '#94a3b8' : '#64748b'
  const splitLineColor = isDark ? 'rgba(148, 163, 184, 0.16)' : '#e2e8f0'
  const tooltipStyle = isDark
    ? { backgroundColor: 'rgba(15, 23, 42, 0.94)', borderColor: '#334155', textStyle: { color: '#f8fafc' } }
    : {}
  const palette = isDark
    ? ['#38bdf8', '#34d399', '#fbbf24', '#a78bfa', '#fb7185', '#22d3ee']
    : ['#3b82f6', '#10b981', '#f59e0b', '#6366f1', '#ec4899', '#14b8a6']

  if (props.type === 'gauge') {
    const rawNum = Number(props.kpiData?.value ?? 0)
    const safeVal = Number.isNaN(rawNum) ? 0 : rawNum
    const isPercent = props.kpiData?.format === 'percent'
    const target = props.targetValue && props.targetValue > 0 ? props.targetValue : isPercent ? 1 : 100
    const pct = Math.max(0, Math.min(100, Number(((safeVal / target) * 100).toFixed(2))))

    instance.setOption(
      {
        tooltip: { ...tooltipStyle, formatter: `{a}<br/>{b}: ${pct}%` },
        series: [
          {
            name: props.kpiData?.label || '达成率',
            type: 'gauge',
            radius: '86%',
            center: ['50%', '52%'],
            startAngle: 205,
            endAngle: -25,
            progress: { show: true, width: 9, roundCap: true },
            axisLine: { lineStyle: { width: 9, color: [[1, isDark ? '#1e293b' : '#e2e8f0']] } },
            pointer: { show: false },
            axisTick: { show: false },
            splitLine: { show: false },
            axisLabel: { show: false },
            title: { show: true, offsetCenter: [0, '74%'], fontSize: 11, color: subTextColor },
            detail: {
              valueAnimation: true,
              fontSize: 20,
              fontWeight: 700,
              color: isDark ? '#38bdf8' : '#0f172a',
              offsetCenter: [0, '6%'],
              formatter: '{value}%'
            },
            itemStyle: { color: palette[0] },
            data: [{ value: pct, name: props.kpiData?.label || '达成率' }]
          }
        ]
      },
      true
    )
    return
  }

  if (props.type === 'pie') {
    const items = props.pieData?.items || []
    const donut = props.chartStyle?.donut !== false
    instance.setOption(
      {
        color: palette,
        tooltip: { ...tooltipStyle, trigger: 'item', formatter: '{b}: {c} ({d}%)' },
        legend: { bottom: 0, textStyle: { color: textColor } },
        series: [
          {
            name: props.pieData?.metricLabel || '分布',
            type: 'pie',
            radius: donut ? ['34%', '56%'] : '56%',
            center: ['50%', '40%'],
            itemStyle: {
              borderRadius: 6,
              borderColor: isDark ? '#0f172a' : '#fff',
              borderWidth: 2
            },
            label: { color: textColor },
            data: items.map((i) => ({ name: i.name, value: Number(i.value) }))
          }
        ]
      },
      true
    )
    return
  }

  if (props.type === 'funnel') {
    const items = props.pieData?.items || []
    instance.setOption(
      {
        color: palette,
        tooltip: { ...tooltipStyle, trigger: 'item', formatter: '{b}: {c}' },
        legend: { bottom: 0, textStyle: { color: textColor } },
        series: [
          {
            name: props.pieData?.metricLabel || '漏斗',
            type: 'funnel',
            left: '10%',
            top: 16,
            bottom: 40,
            width: '80%',
            sort: 'descending',
            gap: 3,
            label: { show: true, position: 'inside', color: '#fff' },
            itemStyle: { borderColor: isDark ? '#0f172a' : '#fff', borderWidth: 1 },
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
  const horizontal = props.type === 'bar' && Boolean(props.chartStyle?.horizontal)
  const stacked = props.type === 'bar' && Boolean(props.chartStyle?.stacked)
  const smooth = props.type === 'line' && props.chartStyle?.smooth !== false
  const area = props.type === 'line' && Boolean(props.chartStyle?.area)

  const categoryAxis = {
    type: 'category' as const,
    data: categories,
    axisLabel: { color: subTextColor },
    axisLine: { lineStyle: { color: splitLineColor } }
  }
  const valueAxis = {
    type: 'value' as const,
    axisLabel: { color: subTextColor },
    splitLine: { lineStyle: { color: splitLineColor } }
  }

  instance.setOption(
    {
      color: palette,
      tooltip: { ...tooltipStyle, trigger: 'axis' },
      legend: { top: 0, textStyle: { color: textColor } },
      grid: { left: 24, right: 24, top: 38, bottom: 20, containLabel: true },
      xAxis: horizontal ? valueAxis : categoryAxis,
      yAxis: horizontal ? categoryAxis : valueAxis,
      series: rawSeries.map((s, idx) => ({
        name: s.label,
        type: props.type,
        smooth,
        stack: stacked ? 'total' : undefined,
        areaStyle: area ? { opacity: isDark ? 0.28 : 0.16 } : undefined,
        barMaxWidth: 42,
        itemStyle: {
          color: palette[idx % palette.length],
          borderRadius: props.type === 'bar' && !stacked ? (horizontal ? [0, 4, 4, 0] : [4, 4, 0, 0]) : 0
        },
        data: s.data.map((v) => Number(v))
      }))
    },
    true
  )
}

function handleResize() {
  instance?.resize()
}

onMounted(() => {
  if (!chartRef.value) return
  instance = echarts.init(chartRef.value)
  instance.on('click', (params: { name?: string; value?: unknown; dataIndex?: number }) => {
    if (!params.name) return
    const displayName = String(params.name)
    let rawValue = displayName
    if ((props.type === 'bar' || props.type === 'line') && typeof params.dataIndex === 'number') {
      rawValue = props.chartData?.rawCategories?.[params.dataIndex] ?? displayName
    } else if ((props.type === 'pie' || props.type === 'funnel') && typeof params.dataIndex === 'number') {
      rawValue = props.pieData?.items?.[params.dataIndex]?.rawName ?? displayName
    }
    emit('point-click', { name: displayName, rawValue, value: params.value })
  })
  renderChart()
  window.addEventListener('resize', handleResize)
  if (typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(handleResize)
    resizeObserver.observe(chartRef.value)
  }
})

watch(
  () => [props.type, props.chartData, props.pieData, props.kpiData, props.targetValue, props.chartStyle, props.theme],
  renderChart,
  { deep: true }
)

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  resizeObserver?.disconnect()
  instance?.dispose()
})
</script>
