<template>
  <div class="workbench">
    <!-- 顶部欢迎横幅与快捷操作 -->
    <section class="hero-banner">
      <div class="hero-left">
        <div class="hero-greet">{{ greetingText }}，{{ authStore.profile?.nickname || authStore.profile?.username }}</div>
        <div class="hero-meta">
          <span>今天是 {{ todayText }}</span>
          <span class="meta-sep">·</span>
          <span>当前角色：{{ authStore.profile?.roles.join(' / ') || '-' }}</span>
          <span class="meta-sep">·</span>
          <el-tag size="small" class="hero-scope-tag">数据范围：{{ dataScopeLabel }}</el-tag>
        </div>
      </div>
      <div class="hero-actions">
        <el-button
          v-if="authStore.hasPerm('sample:order:list')"
          type="primary"
          icon="Document"
          @click="router.push('/modules/sample')"
        >
          示例订单管理
        </el-button>
        <el-button
          v-if="authStore.hasPerm('bi:sales:view')"
          icon="DataAnalysis"
          @click="router.push('/bi/view/sales_overview')"
        >
          销售分析看板
        </el-button>
        <el-button
          v-if="authStore.hasPerm('bi:dashboard:list')"
          icon="MagicStick"
          @click="router.push('/bi-design/dashboards')"
        >
          BI 设计中心
        </el-button>
      </div>
    </section>

    <!-- 四大实时核心指标卡片（自动遵循行级数据权限） -->
    <el-row :gutter="16" class="kpi-row">
      <el-col :xs="24" :sm="12" :lg="6">
        <div class="kpi-card">
          <div class="kpi-icon kpi-icon--blue">
            <el-icon><Coin /></el-icon>
          </div>
          <div class="kpi-body">
            <div class="kpi-title">授权范围总销售额</div>
            <div class="kpi-value">{{ formatCurrency(kpiRevenue) }}</div>
            <div class="kpi-sub">统计周期内累计金额</div>
          </div>
        </div>
      </el-col>

      <el-col :xs="24" :sm="12" :lg="6">
        <div class="kpi-card">
          <div class="kpi-icon kpi-icon--teal">
            <el-icon><Tickets /></el-icon>
          </div>
          <div class="kpi-body">
            <div class="kpi-title">授权订单总笔数</div>
            <div class="kpi-value">{{ kpiOrders }}</div>
            <div class="kpi-sub">当前权限范围订单数</div>
          </div>
        </div>
      </el-col>

      <el-col :xs="24" :sm="12" :lg="6">
        <div class="kpi-card">
          <div class="kpi-icon kpi-icon--indigo">
            <el-icon><TrendCharts /></el-icon>
          </div>
          <div class="kpi-body">
            <div class="kpi-title">平均客单价</div>
            <div class="kpi-value">{{ formatCurrency(kpiAvgOrder) }}</div>
            <div class="kpi-sub">单笔订单平均金额</div>
          </div>
        </div>
      </el-col>

      <el-col :xs="24" :sm="12" :lg="6">
        <div class="kpi-card">
          <div class="kpi-icon kpi-icon--amber">
            <el-icon><Grid /></el-icon>
          </div>
          <div class="kpi-body">
            <div class="kpi-title">已授权业务菜单</div>
            <div class="kpi-value">{{ authStore.menus.length }}</div>
            <div class="kpi-sub">当前账号可访问模块</div>
          </div>
        </div>
      </el-col>
    </el-row>

    <!-- 可视化分析图表区 -->
    <el-row :gutter="16" style="margin-top: 16px">
      <el-col :xs="24" :lg="15" style="margin-bottom: 16px">
        <el-card shadow="never" class="panel-card">
          <template #header>
            <div class="panel-header">
              <div class="panel-title">
                <el-icon><TrendCharts /></el-icon>
                <span>经营销售实时洞察</span>
              </div>
              <div class="panel-tools">
                <el-radio-group v-model="chartTab" size="small">
                  <el-radio-button value="trend">月度趋势</el-radio-button>
                  <el-radio-button value="region">大区对比</el-radio-button>
                </el-radio-group>
                <el-button
                  v-if="authStore.hasPerm('bi:sales:view')"
                  link
                  type="primary"
                  size="small"
                  @click="router.push('/bi/view/sales_overview')"
                >
                  完整看板 →
                </el-button>
              </div>
            </div>
          </template>
          <div v-loading="loadingCharts">
            <BiChartWidget
              v-if="activeChartData"
              :type="chartTab === 'trend' ? 'line' : 'bar'"
              :chart-data="activeChartData"
              height="290px"
            />
            <el-empty v-else description="暂无授权 BI 统计数据" :image-size="68" />
          </div>
        </el-card>
      </el-col>

      <el-col :xs="24" :lg="9" style="margin-bottom: 16px">
        <el-card shadow="never" class="panel-card">
          <template #header>
            <div class="panel-header">
              <div class="panel-title">
                <el-icon><PieChart /></el-icon>
                <span>订单状态占比</span>
              </div>
              <el-tag size="small" type="primary" effect="light">实时统计</el-tag>
            </div>
          </template>
          <div v-loading="loadingCharts">
            <BiChartWidget
              v-if="statusPieData"
              type="pie"
              :pie-data="statusPieData"
              height="290px"
            />
            <el-empty v-else description="暂无分布数据" :image-size="68" />
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 底部业务动态与快捷导航区 -->
    <el-row :gutter="16">
      <el-col :xs="24" :lg="16" style="margin-bottom: 16px">
        <el-card shadow="never" class="panel-card">
          <template #header>
            <div class="panel-header">
              <div class="panel-title">
                <el-icon><List /></el-icon>
                <span>最近销售订单</span>
              </div>
              <el-button
                v-if="authStore.hasPerm('sample:order:list')"
                link
                type="primary"
                size="small"
                @click="router.push('/modules/sample')"
              >
                查看全部 →
              </el-button>
            </div>
          </template>

          <el-table :data="recentOrders" v-loading="loadingOrders" border stripe size="small">
            <el-table-column prop="orderNo" label="订单编号" width="135" align="left" />
            <el-table-column prop="customerName" label="客户名称" min-width="150" align="left" show-overflow-tooltip />
            <el-table-column label="大区" width="85" align="center">
              <template #default="{ row }">{{ dictLabel(regionDict, row.region) }}</template>
            </el-table-column>
            <el-table-column label="金额" width="120" align="right">
              <template #default="{ row }">{{ formatCurrency(row.amount) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="100" align="center">
              <template #default="{ row }">
                <span class="status-dot-wrap">
                  <span
                    class="status-dot"
                    :class="row.status === 'CANCELLED' ? 'status-dot--inactive' : 'status-dot--active'"
                  />
                  <span>{{ dictLabel(statusDict, row.status) }}</span>
                </span>
              </template>
            </el-table-column>
            <el-table-column prop="orderDate" label="下单日期" :width="DATE_COL_WIDTH" align="center" />
          </el-table>
        </el-card>
      </el-col>

      <el-col :xs="24" :lg="8" style="margin-bottom: 16px">
        <el-card shadow="never" class="panel-card">
          <template #header>
            <div class="panel-header">
              <div class="panel-title">
                <el-icon><Compass /></el-icon>
                <span>常用入口</span>
              </div>
            </div>
          </template>
          <div class="shortcut-grid">
            <button
              v-for="item in shortcuts"
              :key="item.path"
              type="button"
              class="shortcut-tile"
              @click="router.push(item.path)"
            >
              <el-icon class="shortcut-icon"><component :is="item.icon" /></el-icon>
              <span>{{ item.label }}</span>
            </button>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
/**
 * 系统工作台首页：
 * 聚合展示当前用户权限范围内的实时经营指标、趋势/分布图表、最近销售订单明细与常用业务入口。
 */
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { sampleOrderApi, type SampleOrder } from '@/modules/sample/api'
import { systemApi, type SysDictData } from '../api/system'
import BiChartWidget from '../bi/BiChartWidget.vue'
import { biApi, type ChartResult, type KpiResult, type PieResult } from '../bi/api'
import { DATE_COL_WIDTH } from '../constants/ui'
import { useAuthStore } from '../stores/auth'

const router = useRouter()
const authStore = useAuthStore()

const loadingCharts = ref(false)
const loadingOrders = ref(false)
const chartTab = ref<'trend' | 'region'>('trend')

const kpiRevenue = ref<number | string>(0)
const kpiOrders = ref<number | string>(0)
const kpiAvgOrder = ref<number | string>(0)
const trendChartData = ref<ChartResult>()
const regionChartData = ref<ChartResult>()
const statusPieData = ref<PieResult>()

const recentOrders = ref<SampleOrder[]>([])
const regionDict = ref<SysDictData[]>([])
const statusDict = ref<SysDictData[]>([])

const scopeMap: Record<string, string> = {
  ALL: '全部数据',
  DEPT_AND_CHILD: '本部门及下级',
  DEPT: '仅本部门',
  SELF: '仅本人'
}

const dataScopeLabel = computed(() => {
  const s = authStore.profile?.dataScope || 'SELF'
  return scopeMap[s] || s
})

const greetingText = computed(() => {
  const hour = new Date().getHours()
  if (hour < 12) return '上午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

const todayText = computed(() => {
  const now = new Date()
  const y = now.getFullYear()
  const m = String(now.getMonth() + 1).padStart(2, '0')
  const d = String(now.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
})

const activeChartData = computed(() =>
  chartTab.value === 'trend' ? trendChartData.value : regionChartData.value
)

const shortcuts = computed(() => {
  const all = [
    { label: '示例订单', path: '/modules/sample', icon: 'Document', perm: 'sample:order:list' },
    { label: '销售看板', path: '/bi/view/sales_overview', icon: 'DataAnalysis', perm: 'bi:sales:view' },
    { label: 'BI 设计中心', path: '/bi-design/dashboards', icon: 'MagicStick', perm: 'bi:dashboard:list' },
    { label: '用户管理', path: '/system/users', icon: 'User', perm: 'system:user:list' },
    { label: '角色权限', path: '/system/roles', icon: 'Avatar', perm: 'system:role:list' },
    { label: '数据字典', path: '/system/dicts', icon: 'Collection', perm: 'system:dict:list' }
  ]
  return all.filter((item) => authStore.hasPerm(item.perm))
})

/** 格式化人民币金额显示 */
function formatCurrency(val: unknown): string {
  const num = Number(val)
  if (Number.isNaN(num)) return '-'
  return `¥${num.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

/** 翻译字典编码为中文标签 */
function dictLabel(list: SysDictData[], val: string): string {
  return list.find((d) => d.itemValue === val)?.label || val
}

/** 并发拉取工作台实时 BI 数据 */
async function loadBiWidgets() {
  if (!authStore.hasPerm('bi:sales:view')) return
  loadingCharts.value = true
  try {
    const [rev, cnt, avg, trend, region, pie] = await Promise.allSettled([
      biApi.queryWidget<KpiResult>('sales_overview', 'kpi_revenue', {}),
      biApi.queryWidget<KpiResult>('sales_overview', 'kpi_orders', {}),
      biApi.queryWidget<KpiResult>('sales_overview', 'kpi_avg_order', {}),
      biApi.queryWidget<ChartResult>('sales_overview', 'chart_monthly_trend', {}),
      biApi.queryWidget<ChartResult>('sales_overview', 'chart_region_bar', {}),
      biApi.queryWidget<PieResult>('sales_overview', 'chart_status_pie', {})
    ])
    if (rev.status === 'fulfilled') kpiRevenue.value = rev.value.value
    if (cnt.status === 'fulfilled') kpiOrders.value = cnt.value.value
    if (avg.status === 'fulfilled') kpiAvgOrder.value = avg.value.value
    if (trend.status === 'fulfilled') trendChartData.value = trend.value
    if (region.status === 'fulfilled') {
      regionChartData.value = {
        ...region.value,
        categories: region.value.categories.map((c) => dictLabel(regionDict.value, c))
      }
    }
    if (pie.status === 'fulfilled') {
      statusPieData.value = {
        ...pie.value,
        items: pie.value.items.map((item) => ({
          ...item,
          name: dictLabel(statusDict.value, item.name)
        }))
      }
    }
  } finally {
    loadingCharts.value = false
  }
}

/** 加载最近 5 条授权范围内的销售订单 */
async function loadRecentOrders() {
  if (!authStore.hasPerm('sample:order:list')) return
  loadingOrders.value = true
  try {
    const page = await sampleOrderApi.list({ page: 1, size: 5 })
    recentOrders.value = page.records
  } finally {
    loadingOrders.value = false
  }
}

onMounted(async () => {
  const [regions, statuses] = await Promise.all([
    systemApi.listDictItems('biz_region'),
    systemApi.listDictItems('biz_order_status')
  ])
  regionDict.value = regions
  statusDict.value = statuses
  await Promise.all([loadBiWidgets(), loadRecentOrders()])
})
</script>

<style scoped>
.workbench {
  display: flex;
  flex-direction: column;
}

.hero-banner {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 22px 26px;
  margin-bottom: 16px;
  border-radius: 12px;
  background: linear-gradient(125deg, #0f172a 0%, #1e3a8a 60%, #0369a1 100%);
  color: #f8fafc;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.12);
}

.hero-greet {
  font-size: 20px;
  font-weight: 700;
  margin-bottom: 6px;
}

.hero-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: #cbd5e1;
}

.meta-sep {
  opacity: 0.45;
}

.hero-scope-tag {
  background: rgba(56, 189, 248, 0.22);
  border-color: rgba(125, 211, 252, 0.55);
  color: #f0f9ff;
  font-weight: 600;
}

.hero-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.kpi-card {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 18px 20px;
  background: #ffffff;
  border-radius: 10px;
  border: 1px solid #eef2f7;
  box-shadow: 0 1px 4px rgba(15, 23, 42, 0.04);
  margin-bottom: 8px;
  transition: transform 0.18s ease, box-shadow 0.18s ease;
}

.kpi-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 6px 16px rgba(15, 23, 42, 0.08);
}

.kpi-icon {
  flex-shrink: 0;
  width: 48px;
  height: 48px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
}

.kpi-icon--blue {
  background: #eff6ff;
  color: #1e9fff;
}

.kpi-icon--teal {
  background: #f0fdfa;
  color: #16baaa;
}

.kpi-icon--indigo {
  background: #eef2ff;
  color: #6366f1;
}

.kpi-icon--amber {
  background: #fffbeb;
  color: #f59e0b;
}

.kpi-title {
  font-size: 12.5px;
  color: #64748b;
}

.kpi-value {
  margin: 4px 0 2px;
  font-size: 22px;
  font-weight: 700;
  color: #0f172a;
}

.kpi-sub {
  font-size: 11.5px;
  color: #94a3b8;
}

.panel-card {
  border-radius: 10px;
  border: 1px solid #eef2f7;
}

.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.panel-title {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 14.5px;
  font-weight: 600;
  color: #0f172a;
}

.panel-tools {
  display: inline-flex;
  align-items: center;
  gap: 12px;
}

.shortcut-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.shortcut-tile {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 14px 8px;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
  background: #f8fafc;
  color: #334155;
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.16s ease;
}

.shortcut-tile:hover {
  border-color: #1e9fff;
  background: #f0f9ff;
  color: #1e9fff;
}

.shortcut-icon {
  font-size: 20px;
}
</style>
