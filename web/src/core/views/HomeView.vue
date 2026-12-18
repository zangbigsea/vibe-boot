<template>
  <div class="home-wrap">
    <el-row :gutter="16">
      <el-col :xs="24" :sm="8">
        <el-card shadow="never">
          <el-statistic title="当前登录用户" :value="authStore.profile?.nickname || '-'" />
          <div class="stat-sub">角色：{{ authStore.profile?.roles.join(', ') }}</div>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="8">
        <el-card shadow="never">
          <el-statistic title="行级数据权限" :value="authStore.profile?.dataScope || '-'" />
          <div class="stat-sub">由后端 DataScopeSpecs 自动注入过滤</div>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="8">
        <el-card shadow="never">
          <el-statistic title="可用业务菜单数" :value="menuCount" />
          <div class="stat-sub">通过 ModuleSpec SPI 启动自动注册</div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16" style="margin-top: 16px">
      <el-col :xs="24" :lg="14">
        <el-card shadow="never">
          <template #header>
            <div class="card-header">
              <span>Vibe Coding 三步扩展业务</span>
              <el-tag type="success" size="small">Phase 1 MVP Ready</el-tag>
            </div>
          </template>
          <el-steps direction="vertical" :active="3">
            <el-step
              title="1. 阅读规范 AGENTS.md 与黄金范例 modules/sample"
              description="AI 只在 backend/modules/<biz>/ 与 web/modules/<biz>/ 中工作，core/ 底座保持冻结安全。"
            />
            <el-step
              title="2. 新增 4 文件垂直切片 + Flyway 迁移 SQL"
              description="Entity + Repository + Controller + ModuleSpec（启动自动同步菜单与权限，无需手写菜单 SQL）。"
            />
            <el-step
              title="3. 运行 .\scripts\verify.ps1 完成自动自检"
              description="自动运行 ArchUnit 架构护栏、Hibernate Schema 校验、MockMvc 集成测试与前端 TypeScript 构建。"
            />
          </el-steps>
        </el-card>
      </el-col>

      <el-col :xs="24" :lg="10">
        <el-card shadow="never">
          <template #header>
            <div class="card-header">
              <span>ECharts 渲染预览 (Phase 2 BI 就绪)</span>
              <el-tag type="info" size="small">schemas/dashboard.schema.json</el-tag>
            </div>
          </template>
          <div ref="chartRef" style="width: 100%; height: 260px"></div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
/**
 * 系统工作台首页：展示当前用户数据权限摘要、Vibe Coding 三步开发指引及 ECharts 图表预览。
 */
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { useAuthStore } from '../stores/auth'

const authStore = useAuthStore()
const chartRef = ref<HTMLDivElement>()
let chartInstance: echarts.ECharts | null = null

/** 当前用户可见顶级菜单数量 */
const menuCount = computed(() => authStore.menus.length)

/** 挂载时初始化 ECharts 示例柱状图 */
onMounted(() => {
  if (!chartRef.value) return
  chartInstance = echarts.init(chartRef.value)
  chartInstance.setOption({
    tooltip: { trigger: 'axis' },
    grid: { left: 45, right: 20, top: 20, bottom: 30 },
    xAxis: {
      type: 'category',
      data: ['华东', '华南', '华北', '西部']
    },
    yAxis: { type: 'value' },
    series: [
      {
        name: '示例销售额(千元)',
        type: 'bar',
        barWidth: '42%',
        itemStyle: { color: '#3b82f6', borderRadius: [4, 4, 0, 0] },
        data: [189.5, 86.5, 128.0, 69.0]
      }
    ]
  })
})

onBeforeUnmount(() => {
  chartInstance?.dispose()
})
</script>

<style scoped>
.stat-sub {
  margin-top: 8px;
  font-size: 12px;
  color: #64748b;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 600;
}
</style>
