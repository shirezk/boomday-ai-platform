<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import {
  getDashboardOverview,
  getModuleStats,
  getTaskTrend,
  getModelHealthOverview,
  getQueueStatus,
  getRecentAlerts
} from '../../api/dashboard'

const router = useRouter()

// 核心指标数据
const overview = ref({
  totalUsers: 0,
  todayNewUsers: 0,
  totalTasks: 0,
  todayTasks: 0,
  totalRevenue: 0,
  totalCost: 0,
  successRate: 0,
  activeUsers: 0,
  revenueGrowth: 0,
  taskGrowth: 0,
  activeUserGrowth: 0,
  modelCount: 0,
  activeAlertCount: 0
})

const cards = [
  {
    key: 'totalRevenue',
    label: '实收金额(元)',
    icon: 'Money',
    color: 'orange',
    growthKey: 'revenueGrowth'
  },
  { key: 'totalCost', label: '消耗积分', icon: 'Coin', color: 'purple' },
  { key: 'successRate', label: '任务成功率(%)', icon: 'CircleCheck', color: 'green' },
  {
    key: 'activeUsers',
    label: '活跃用户(近7天)',
    icon: 'User',
    color: 'blue',
    growthKey: 'activeUserGrowth'
  },
  {
    key: 'totalUsers',
    label: '总用户数',
    icon: 'Avatar',
    color: 'cyan',
    subKey: 'todayNewUsers',
    subLabel: '今日新增'
  },
  {
    key: 'totalTasks',
    label: '总任务数',
    icon: 'Document',
    color: 'green',
    subKey: 'todayTasks',
    subLabel: '今日任务',
    growthKey: 'taskGrowth'
  }
]

function formatGrowth(value) {
  if (value === null || value === undefined) return '-'
  const num = Number(value)
  return `${num > 0 ? '+' : ''}${num}%`
}

function growthClass(value) {
  if (value === null || value === undefined) return ''
  return Number(value) >= 0 ? 'growth-up' : 'growth-down'
}

// 模块占比
const moduleTaskStats = ref([])
// 任务趋势数据
const taskTrendData = ref({ dates: [], counts: [] })
// 模型健康列表
const modelHealthList = ref([])
// 队列状态
const queueStatus = ref({ pending: 0, failed: 0, successToday: 0 })
// 最近告警
const recentAlerts = ref([])
const loading = ref(false)

const hasTrendData = computed(() => {
  const counts = taskTrendData.value.counts || []
  return counts.length > 0 && counts.some((c) => c > 0)
})

// 数据看板整体是否为空（用于显示「建设中」状态）
const isDashboardEmpty = computed(() => {
  return (
    !loading.value &&
    (moduleTaskStats.value || []).length === 0 &&
    !hasTrendData.value &&
    (modelHealthList.value || []).length === 0 &&
    (recentAlerts.value || []).length === 0
  )
})

function goToDashboard() {
  router.push('/dashboard')
}

// 图表引用
const pieChartRef = ref(null)
const lineChartRef = ref(null)
let pieChart = null
let lineChart = null

const chartColors = ['#d4a857', '#b89042', '#e0bc7a', '#e8cf95', '#f0dfb0', '#f5e8c5']

// 级别颜色映射
const levelTagType = {
  critical: 'danger',
  warning: 'warning',
  info: 'info'
}
const levelText = {
  critical: '严重',
  warning: '警告',
  info: '提示'
}
const statusText = {
  active: '活跃',
  acknowledged: '已确认',
  resolved: '已解决'
}
const statusTagType = {
  active: 'danger',
  acknowledged: 'warning',
  resolved: 'success'
}
const healthStatusText = {
  healthy: '健康',
  unhealthy: '异常',
  unknown: '未知'
}
const healthStatusType = {
  healthy: 'success',
  unhealthy: 'danger',
  unknown: 'info'
}

async function fetchOverview() {
  try {
    const res = await getDashboardOverview()
    if (res.data) overview.value = { ...overview.value, ...res.data }
  } catch (e) {
    console.error('获取总览数据失败', e)
  }
}

async function fetchModuleStats() {
  try {
    const res = await getModuleStats()
    if (res.data && res.data.moduleTaskStats) {
      moduleTaskStats.value = res.data.moduleTaskStats
      renderPieChart(res.data.moduleTaskStats)
    }
  } catch (e) {
    console.error('获取模块统计失败', e)
  }
}

async function fetchTaskTrend() {
  try {
    const res = await getTaskTrend()
    if (res.data) {
      taskTrendData.value = res.data
      renderLineChart(res.data)
    }
  } catch (e) {
    console.error('获取任务趋势失败', e)
  }
}

async function fetchModelHealth() {
  try {
    const res = await getModelHealthOverview()
    if (res.data) modelHealthList.value = res.data
  } catch (e) {
    console.error('获取模型健康失败', e)
  }
}

async function fetchQueueStatus() {
  try {
    const res = await getQueueStatus()
    if (res.data) queueStatus.value = res.data
  } catch (e) {
    console.error('获取队列状态失败', e)
  }
}

async function fetchAlerts() {
  try {
    const res = await getRecentAlerts()
    if (res.data) recentAlerts.value = res.data
  } catch (e) {
    console.error('获取告警失败', e)
  }
}

function renderPieChart(data) {
  if (!pieChartRef.value) return
  if (!pieChart) {
    pieChart = echarts.init(pieChartRef.value)
  }
  const pieData = (data || []).map((item) => ({
    name: item.module || '未知',
    value: item.count
  }))
  pieChart.setOption({
    color: chartColors,
    tooltip: { trigger: 'item', formatter: '{b}: {c} ({d}%)' },
    legend: {
      bottom: 0,
      type: 'scroll',
      textStyle: {
        fontFamily: "'Source Serif 4', Georgia, serif",
        fontSize: 12
      }
    },
    series: [
      {
        name: '模块占比',
        type: 'pie',
        radius: ['45%', '70%'],
        center: ['50%', '45%'],
        avoidLabelOverlap: true,
        itemStyle: { borderRadius: 0, borderColor: '#fff', borderWidth: 2 },
        label: {
          show: true,
          formatter: '{b}\n{c}',
          fontFamily: "'Source Serif 4', Georgia, serif",
          fontSize: 12
        },
        labelLine: { show: true, length: 10, length2: 10 },
        data: pieData
      }
    ]
  })
}

function renderLineChart(data) {
  if (!lineChartRef.value) return
  if (!lineChart) {
    lineChart = echarts.init(lineChartRef.value)
  }
  const dates = (data && data.dates) || []
  const counts = (data && data.counts) || []
  lineChart.setOption({
    color: chartColors,
    tooltip: { trigger: 'axis' },
    grid: { left: '3%', right: '4%', bottom: '10%', top: '15%', containLabel: true },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: dates,
      axisTick: { alignWithLabel: true },
      axisLine: { lineStyle: { color: '#1a1a1a' } },
      axisLabel: {
        fontFamily: "'Source Serif 4', Georgia, serif",
        fontSize: 11
      }
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      axisLine: { show: false },
      axisTick: { show: false },
      splitLine: { lineStyle: { color: '#e5e5e0', type: 'dashed' } },
      axisLabel: {
        fontFamily: "'Source Serif 4', Georgia, serif",
        fontSize: 11
      }
    },
    series: [
      {
        name: '任务数',
        type: 'line',
        smooth: false,
        symbol: 'circle',
        symbolSize: 5,
        lineStyle: { width: 2, color: '#d4a857' },
        itemStyle: { color: '#d4a857' },
        areaStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(212,168,87,0.15)' },
            { offset: 1, color: 'rgba(212,168,87,0.01)' }
          ])
        },
        data: counts
      }
    ]
  })
}

function handleResize() {
  pieChart && pieChart.resize()
  lineChart && lineChart.resize()
}

async function loadAll() {
  loading.value = true
  try {
    await Promise.all([
      fetchOverview(),
      fetchModuleStats(),
      fetchTaskTrend(),
      fetchModelHealth(),
      fetchQueueStatus(),
      fetchAlerts()
    ])
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await nextTick()
  loadAll()
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  pieChart && pieChart.dispose()
  lineChart && lineChart.dispose()
})
</script>

<template>
  <div v-loading="loading" class="dashboard-advanced std-page">
    <div class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">ANALYTICS</span>
        <h1 class="std-page-title">数据分析</h1>
        <p class="std-page-lede">全平台核心运营数据分析</p>
      </div>
    </div>

    <div v-if="isDashboardEmpty" class="building-state">
      <div class="building-illustration">
        <el-icon class="building-icon"><DataAnalysis /></el-icon>
        <span class="building-emoji">🚧</span>
      </div>
      <h2 class="building-title">数据看板建设中</h2>
      <p class="building-desc">我们正在整合更丰富的数据分析能力，预计近期上线，敬请期待</p>
      <el-button type="primary" class="building-btn" @click="goToDashboard"> 返回仪表盘 </el-button>
    </div>

    <template v-else>
      <div class="adv-section">
        <div class="std-section-head">
          <span class="std-section-num">I.</span>
          <h2 class="std-section-title">核心指标</h2>
        </div>
        <div class="std-stat-row adv-stats-row">
          <div v-for="card in cards" :key="card.key" class="std-stat-card">
            <span class="std-stat-label">{{ card.label }}</span>
            <span class="std-stat-value">{{ overview[card.key] || 0 }}</span>
            <span v-if="card.subKey" class="std-stat-caption"
              >{{ card.subLabel }}: {{ overview[card.subKey] || 0 }}</span
            >
            <span
              v-if="card.growthKey"
              class="std-stat-caption"
              :class="growthClass(overview[card.growthKey])"
            >
              环比 {{ formatGrowth(overview[card.growthKey]) }}
            </span>
          </div>
        </div>
      </div>

      <div class="adv-section">
        <div class="std-section-head">
          <span class="std-section-num">II.</span>
          <h2 class="std-section-title">数据概览</h2>
        </div>
        <div class="middle-section">
          <div class="std-chart-grid middle-left">
            <div class="std-section chart-card">
              <div class="std-section-head">
                <h3 class="std-section-title">模块任务占比</h3>
              </div>
              <div class="std-section-body chart-wrap">
                <div ref="pieChartRef" class="chart-box pie-box"></div>
                <div v-if="!moduleTaskStats.length" class="chart-empty">
                  <el-empty description="暂无模块统计数据" :image-size="80" />
                </div>
              </div>
            </div>
            <div class="std-section chart-card">
              <div class="std-section-head">
                <h3 class="std-section-title">任务趋势（近30天）</h3>
              </div>
              <div class="std-section-body chart-wrap">
                <div ref="lineChartRef" class="chart-box line-box"></div>
                <div v-if="!hasTrendData" class="chart-empty">
                  <el-empty description="暂无任务趋势数据" :image-size="80" />
                </div>
              </div>
            </div>
          </div>

          <div class="middle-right">
            <div class="std-section info-card">
              <div class="std-section-head card-header-row">
                <h3 class="std-section-title">模型健康状态</h3>
                <span class="card-badge">{{ modelHealthList.length }} 个</span>
              </div>
              <div class="std-section-body">
                <div class="model-list">
                  <div v-for="m in modelHealthList" :key="m.id" class="model-item">
                    <div class="model-info">
                      <span class="model-name">{{ m.name }}</span>
                      <span class="model-provider">{{ m.provider }}</span>
                    </div>
                    <div class="model-meta">
                      <span class="health-tag" :class="m.healthStatus">
                        {{ healthStatusText[m.healthStatus] || m.healthStatus }}
                      </span>
                      <span class="response-ms">{{ m.avgResponseMs }}ms</span>
                    </div>
                  </div>
                  <el-empty
                    v-if="!modelHealthList.length"
                    description="暂无模型"
                    :image-size="60"
                  />
                </div>
              </div>
            </div>

            <div class="std-section info-card">
              <div class="std-section-head">
                <h3 class="std-section-title">队列状态</h3>
              </div>
              <div class="std-section-body">
                <div class="queue-grid">
                  <div class="queue-item">
                    <div class="queue-num warning">{{ queueStatus.pending }}</div>
                    <div class="queue-label">待处理</div>
                  </div>
                  <div class="queue-item">
                    <div class="queue-num danger">{{ queueStatus.failed }}</div>
                    <div class="queue-label">失败</div>
                  </div>
                  <div class="queue-item">
                    <div class="queue-num success">{{ queueStatus.successToday }}</div>
                    <div class="queue-label">今日成功</div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>

      <div class="adv-section">
        <div class="std-section-head">
          <span class="std-section-num">III.</span>
          <h2 class="std-section-title">最近告警</h2>
        </div>
        <div class="std-table-card alert-card">
          <div class="std-table-head card-header-row">
            <span class="std-table-title">最近告警</span>
            <span class="card-badge danger">{{ overview.activeAlertCount }} 活跃</span>
          </div>
          <el-table :data="recentAlerts" class="alert-table" size="default">
            <el-table-column label="级别" width="90">
              <template #default="{ row }">
                <span class="alert-level-tag" :class="row.level">
                  {{ levelText[row.level] || row.level }}
                </span>
              </template>
            </el-table-column>
            <el-table-column prop="title" label="标题" min-width="180" show-overflow-tooltip />
            <el-table-column prop="type" label="类型" width="130" />
            <el-table-column prop="source" label="来源" width="110" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <span class="status-tag" :class="row.status">
                  {{ statusText[row.status] || row.status }}
                </span>
              </template>
            </el-table-column>
            <el-table-column prop="createTime" label="时间" width="170" />
          </el-table>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.dashboard-advanced {
  max-width: 100%;
}

.adv-section {
  margin-bottom: 20px;
}

.adv-section .std-section-head {
  margin-bottom: 16px;
  padding: 0;
  border-bottom: 1px solid var(--ds-border-light);
}

/* 统计卡片行：6 个卡片在 4 列网格中自动换行 */
.adv-stats-row {
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
}

.adv-stats-row .std-stat-card {
  text-align: left;
}

.growth-up {
  color: var(--ds-success);
}

.growth-down {
  color: var(--ds-danger);
}

.card-header-row {
  justify-content: space-between;
}

.card-header-row .std-section-title {
  margin: 0;
}

.card-badge {
  font-size: 12px;
  padding: 4px 12px;
  border: 1px solid var(--ds-border-light);
  color: var(--ds-text-secondary);
  font-family: var(--ds-font-body);
  border-radius: 6px;
}

.card-badge.danger {
  border-color: var(--ds-danger);
  color: var(--ds-danger);
}

.middle-section {
  display: flex;
  gap: 20px;
}

.middle-left {
  flex: 1;
  min-width: 0;
}

.middle-right {
  flex: 0 0 380px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.chart-card {
  margin-bottom: 0;
}

.chart-box {
  width: 100%;
}

.pie-box {
  height: 280px;
}

.line-box {
  height: 280px;
}

.chart-wrap {
  position: relative;
}

.chart-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ds-bg-elevated);
  z-index: 1;
}

.model-list {
  max-height: 260px;
  overflow-y: auto;
}

.model-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 0;
  border-bottom: 1px solid var(--ds-border-light);
}

.model-item:last-child {
  border-bottom: none;
}

.model-info {
  display: flex;
  flex-direction: column;
}

.model-name {
  font-family: var(--ds-font-body);
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
}

.model-provider {
  font-size: 12px;
  color: var(--ds-text-secondary);
  margin-top: 2px;
  font-style: normal;
}

.model-meta {
  display: flex;
  align-items: center;
  gap: 10px;
}

.health-tag {
  display: inline-block;
  padding: 2px 10px;
  font-size: 12px;
  font-family: var(--ds-font-body);
  border: 1px solid transparent;
  border-radius: 6px;
}

.health-tag.healthy {
  border-color: var(--ds-success);
  color: var(--ds-success);
}

.health-tag.unhealthy {
  border-color: var(--ds-danger);
  color: var(--ds-danger);
}

.health-tag.unknown {
  border-color: var(--ds-text-tertiary);
  color: var(--ds-text-tertiary);
}

.response-ms {
  font-size: 12px;
  color: var(--ds-text-secondary);
  font-family: var(--ds-font-body);
}

.queue-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
}

.queue-item {
  text-align: center;
  padding: 20px 12px;
  border: 1px solid var(--ds-border-light);
  border-radius: var(--ds-radius);
}

.queue-num {
  font-family: var(--ds-font-display);
  font-size: 28px;
  font-weight: 700;
  line-height: 1.2;
}

.queue-num.warning {
  color: var(--ds-warning);
}
.queue-num.danger {
  color: var(--ds-danger);
}
.queue-num.success {
  color: var(--ds-success);
}

.queue-label {
  font-size: 12px;
  color: var(--ds-text-secondary);
  margin-top: 4px;
  font-family: var(--ds-font-body);
  text-transform: none;
  letter-spacing: 0.5px;
}

.alert-table {
  --el-table-border-color: var(--ds-border-light);
  --el-table-header-bg-color: var(--ds-bg-elevated);
  --el-table-row-hover-bg-color: var(--ds-bg);
}

.alert-table :deep(.el-table__header th) {
  font-family: var(--ds-font-body);
  font-weight: 600;
  font-size: 12px;
  text-transform: none;
  letter-spacing: 1px;
  color: var(--ds-text);
  border-bottom: 1px solid var(--ds-border);
  background: var(--ds-bg-elevated);
}

.alert-table :deep(.el-table__body td) {
  font-family: var(--ds-font-body);
  font-size: 14px;
  color: var(--ds-text);
  border-bottom: 1px solid var(--ds-border-light);
}

.alert-table :deep(.el-table__row:hover > td) {
  background-color: var(--ds-bg);
}

.alert-level-tag {
  display: inline-block;
  padding: 2px 10px;
  font-size: 12px;
  font-family: var(--ds-font-body);
  border: 1px solid transparent;
  border-radius: 6px;
}

.alert-level-tag.critical {
  border-color: var(--ds-danger);
  color: var(--ds-danger);
}

.alert-level-tag.warning {
  border-color: var(--ds-warning);
  color: var(--ds-warning);
}

.alert-level-tag.info {
  border-color: var(--ds-text-tertiary);
  color: var(--ds-text-tertiary);
}

.status-tag {
  display: inline-block;
  padding: 2px 10px;
  font-size: 12px;
  font-family: var(--ds-font-body);
  border: 1px solid transparent;
  border-radius: 6px;
}

.status-tag.active {
  border-color: var(--ds-danger);
  color: var(--ds-danger);
}

.status-tag.acknowledged {
  border-color: var(--ds-warning);
  color: var(--ds-warning);
}

.status-tag.resolved {
  border-color: var(--ds-success);
  color: var(--ds-success);
}

.building-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 80px 24px;
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border-light);
  border-radius: var(--ds-radius);
  text-align: center;
}

.building-illustration {
  position: relative;
  width: 120px;
  height: 120px;
  border: 1px solid var(--ds-border-light);
  border-radius: var(--ds-radius);
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 28px;
}

.building-icon {
  font-size: 48px;
  color: var(--ds-text);
}

.building-emoji {
  position: absolute;
  bottom: -12px;
  right: -12px;
  font-size: 28px;
  background: var(--ds-bg);
  width: 40px;
  height: 40px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--ds-border-light);
  border-radius: var(--ds-radius);
}

.building-title {
  font-family: var(--ds-font-display);
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 12px 0;
  letter-spacing: -0.01em;
}

.building-desc {
  font-family: var(--ds-font-body);
  font-size: 14px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
  max-width: 420px;
  margin: 0 0 28px 0;
  font-style: normal;
}

.building-btn {
  min-width: 140px;
}

@media (max-width: 1200px) {
  .middle-section {
    flex-direction: column;
  }

  .middle-right {
    flex: 1;
  }
}

@media (max-width: 768px) {
  .adv-stats-row {
    grid-template-columns: repeat(2, 1fr);
  }

  .middle-left {
    grid-template-columns: 1fr;
  }

  .queue-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 480px) {
  .adv-stats-row {
    grid-template-columns: 1fr;
  }
}
</style>
