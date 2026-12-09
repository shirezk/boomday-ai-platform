<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { useAuthStore } from '../store/auth'
import { getDashboardStats, getDashboardCharts } from '../api/dashboard'
import { User, Document, Coin, Cpu, ArrowDown, ArrowRight } from '@element-plus/icons-vue'

const router = useRouter()
const store = useAuthStore()

const stats = ref({
  userCount: 0,
  todayTaskCount: 0,
  totalPoints: 0,
  modelCallCount: 0
})
const loading = ref(false)

function fmtGrowth(value) {
  const num = Number(value || 0)
  return `${num >= 0 ? '+' : ''}${num.toFixed(1)}%`
}

const statCards = computed(() => [
  {
    key: 'userCount',
    label: '用户总数',
    icon: User,
    number: '01',
    trend: fmtGrowth(stats.value.userGrowth),
    trendUp: Number(stats.value.userGrowth || 0) >= 0,
    description: '近7天新增较前7天'
  },
  {
    key: 'todayTaskCount',
    label: '今日任务',
    icon: Document,
    number: '02',
    trend: fmtGrowth(stats.value.taskGrowth),
    trendUp: Number(stats.value.taskGrowth || 0) >= 0,
    description: '今日较昨日环比'
  },
  {
    key: 'totalPoints',
    label: '积分总额',
    icon: Coin,
    number: '03',
    trend: fmtGrowth(stats.value.pointsGrowth),
    trendUp: Number(stats.value.pointsGrowth || 0) >= 0,
    description: '近7天发放较前7天'
  },
  {
    key: 'modelCallCount',
    label: '模型调用',
    icon: Cpu,
    number: '04',
    trend: fmtGrowth(stats.value.callGrowth),
    trendUp: Number(stats.value.callGrowth || 0) >= 0,
    description: '近7天调用较前7天'
  }
])

const quickActions = [
  { name: '用户管理', desc: '管理平台用户账户', icon: User, path: '/users' },
  { name: '任务审计', desc: '审核所有生成任务', icon: Document, path: '/tasks' },
  { name: 'LLM模型', desc: '配置 AI 模型参数', icon: Cpu, path: '/llmModels' },
  { name: '会员管理', desc: '配置会员权益体系', icon: Coin, path: '/membership' }
]

const pieChartRef = ref(null)
const lineChartRef = ref(null)
const barChartRef = ref(null)
let pieChart = null
let lineChart = null
let barChart = null

const chartAccent = '#d4a857'
const chartRed = '#b89042'

async function fetchStats() {
  loading.value = true
  try {
    const res = await getDashboardStats()
    if (res.data) {
      stats.value = res.data
    }
  } catch (e) {
    console.error('获取统计数据失败', e)
  } finally {
    loading.value = false
  }
}

async function fetchCharts() {
  try {
    const res = await getDashboardCharts()
    if (res.data) {
      renderPieChart(res.data.platformDistribution)
      renderLineChart(res.data.modelCallTrend)
      renderBarChart(res.data.taskCountTrend)
    }
  } catch (e) {
    console.error('获取图表数据失败', e)
  }
}

function renderPieChart(data) {
  if (!pieChartRef.value) return
  pieChart = echarts.init(pieChartRef.value)
  const colors = ['#d4a857', '#b89042', '#e0bc7a', '#e8cf95', '#f0dfb0', '#f5e8c5']
  pieChart.setOption({
    color: colors,
    tooltip: { trigger: 'item', formatter: '{b}: {c} ({d}%)' },
    legend: {
      bottom: 0,
      type: 'scroll',
      textStyle: { fontSize: 11, color: '#4A4A4A', fontFamily: "'Source Serif 4', serif" }
    },
    series: [
      {
        name: '平台分布',
        type: 'pie',
        radius: ['42%', '68%'],
        center: ['50%', '42%'],
        avoidLabelOverlap: true,
        itemStyle: {
          borderColor: '#fff',
          borderWidth: 2
        },
        label: {
          show: true,
          formatter: '{b}\n{d}%',
          fontSize: 11,
          lineHeight: 16,
          color: '#1A1A1A',
          fontFamily: "'Source Serif 4', serif"
        },
        labelLine: {
          show: true,
          length: 10,
          length2: 10,
          lineStyle: { color: '#E0DFD8' }
        },
        data: data || [],
        emphasis: {
          scale: true,
          scaleSize: 4,
          itemStyle: {
            shadowBlur: 12,
            shadowColor: 'rgba(26, 26, 26, 0.2)'
          }
        }
      }
    ]
  })
}

function renderLineChart(data) {
  if (!lineChartRef.value) return
  lineChart = echarts.init(lineChartRef.value)
  const dates = (data && data.dates) || []
  const seriesMap = (data && data.series) || {}
  const series = Object.keys(seriesMap).map((name, idx) => ({
    name,
    type: 'line',
    smooth: false,
    symbol: 'circle',
    symbolSize: 6,
    lineStyle: { width: 2 },
    itemStyle: {
      borderWidth: 2,
      borderColor: '#fff'
    },
    areaStyle: {
      opacity: 0.06
    },
    data: seriesMap[name] || []
  }))
  const lineColors = ['#d4a857', '#b89042', '#e0bc7a', '#e8cf95', '#f0dfb0', '#f5e8c5']
  lineChart.setOption({
    color: lineColors,
    tooltip: {
      trigger: 'axis',
      backgroundColor: '#fff',
      borderColor: '#E0DFD8',
      borderWidth: 1,
      textStyle: { color: '#1A1A1A', fontFamily: "'Source Serif 4', serif", fontSize: 12 },
      axisPointer: { type: 'line', lineStyle: { color: '#d4a857', width: 1 } }
    },
    legend: {
      bottom: 0,
      type: 'scroll',
      textStyle: { fontSize: 11, color: '#4A4A4A', fontFamily: "'Source Serif 4', serif" },
      icon: 'roundRect'
    },
    grid: { left: '2%', right: '3%', bottom: '18%', top: '10%', containLabel: true },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: dates,
      axisTick: { show: false },
      axisLine: { lineStyle: { color: '#E0DFD8' } },
      axisLabel: {
        fontSize: 10,
        color: '#8A8A82',
        fontFamily: "'Source Serif 4', serif",
        fontStyle: 'italic'
      }
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: '#F0EFEA', type: 'dashed' } },
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { fontSize: 10, color: '#8A8A82', fontFamily: "'Source Serif 4', serif" }
    },
    series
  })
}

function renderBarChart(data) {
  if (!barChartRef.value) return
  barChart = echarts.init(barChartRef.value)
  const dates = (data && data.dates) || []
  const seriesMap = (data && data.series) || {}
  const barColors = ['#d4a857', '#b89042', '#e0bc7a', '#e8cf95', '#f0dfb0', '#f5e8c5']
  const series = Object.keys(seriesMap).map((name, idx) => ({
    name,
    type: 'bar',
    barWidth: '28%',
    itemStyle: {
      borderRadius: 0,
      color: barColors[idx % barColors.length]
    },
    data: seriesMap[name] || []
  }))
  barChart.setOption({
    color: barColors,
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(26, 26, 26, 0.04)' } },
      backgroundColor: '#fff',
      borderColor: '#E0DFD8',
      borderWidth: 1,
      textStyle: { color: '#1A1A1A', fontFamily: "'Source Serif 4', serif", fontSize: 12 }
    },
    legend: {
      bottom: 0,
      type: 'scroll',
      textStyle: { fontSize: 11, color: '#4A4A4A', fontFamily: "'Source Serif 4', serif" },
      icon: 'roundRect'
    },
    grid: { left: '2%', right: '3%', bottom: '18%', top: '10%', containLabel: true },
    xAxis: {
      type: 'category',
      data: dates,
      axisTick: { show: false },
      axisLine: { lineStyle: { color: '#E0DFD8' } },
      axisLabel: {
        fontSize: 10,
        color: '#8A8A82',
        fontFamily: "'Source Serif 4', serif",
        fontStyle: 'italic'
      }
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: '#F0EFEA', type: 'dashed' } },
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { fontSize: 10, color: '#8A8A82', fontFamily: "'Source Serif 4', serif" }
    },
    series
  })
}

function handleResize() {
  pieChart && pieChart.resize()
  lineChart && lineChart.resize()
  barChart && barChart.resize()
}

function goTo(path) {
  router.push(path)
}

function getPath(key) {
  const map = {
    userCount: '/users',
    todayTaskCount: '/tasks',
    totalPoints: '/finance',
    modelCallCount: '/llmModels'
  }
  return map[key] || '/dashboard'
}

onMounted(async () => {
  fetchStats()
  await nextTick()
  fetchCharts()
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  pieChart && pieChart.dispose()
  lineChart && lineChart.dispose()
  barChart && barChart.dispose()
})
</script>

<template>
  <div v-loading="loading" class="dashboard std-page">
    <div class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">{{
          new Date().toLocaleDateString('zh-CN', { year: 'numeric', month: 'long', day: 'numeric' })
        }}</span>
        <h1 class="std-page-title">运营数据周刊</h1>
        <p class="std-page-lede">
          {{
            new Date().getHours() < 12 ? '早安' : new Date().getHours() < 18 ? '午安' : '晚安'
          }}，<strong>{{
            store.adminInfo?.nickname || store.adminInfo?.username || '管理员'
          }}</strong
          >。 以下是今日平台核心运营数据摘要。
        </p>
      </div>
      <div class="std-page-head-right">
        <div class="hero-highlight">
          <span class="highlight-label">今日概览</span>
          <span class="highlight-value">{{ stats.todayTaskCount.toLocaleString() }}</span>
          <span class="highlight-desc">项生成任务</span>
          <div class="highlight-rule"></div>
        </div>
      </div>
    </div>

    <section class="stats-section">
      <div class="std-section-head">
        <span class="std-section-num">I.</span>
        <h2 class="std-section-title">核心指标</h2>
      </div>
      <div class="std-stat-row">
        <article
          v-for="card in statCards"
          :key="card.key"
          class="stat-card"
          @click="goTo(getPath(card.key))"
        >
          <div class="stat-top">
            <span class="stat-number">{{ card.number }}</span>
            <el-icon class="stat-icon">
              <component :is="card.icon" />
            </el-icon>
          </div>
          <div class="stat-value-wrap">
            <span class="stat-value">{{ stats[card.key].toLocaleString() }}</span>
            <div class="stat-trend" :class="{ up: card.trendUp, down: !card.trendUp }">
              <span>{{ card.trend }}</span>
            </div>
          </div>
          <div class="stat-bottom">
            <span class="stat-label">{{ card.label }}</span>
            <span class="stat-desc">{{ card.description }}</span>
          </div>
          <div class="stat-rule"></div>
        </article>
      </div>
    </section>

    <section class="chart-section">
      <div class="std-section-head">
        <span class="std-section-num">II.</span>
        <h2 class="std-section-title">趋势分析</h2>
      </div>
      <div class="std-chart-grid">
        <div class="chart-card">
          <div class="card-head">
            <div>
              <h3 class="card-title">模型调用趋势</h3>
              <span class="card-sub"><em>近 7 天调用数据</em></span>
            </div>
            <button class="card-link" @click="router.push('/llmModels')">
              查看详情 <el-icon><ArrowRight /></el-icon>
            </button>
          </div>
          <div ref="lineChartRef" class="chart line-chart"></div>
        </div>
        <div class="chart-card">
          <div class="card-head">
            <div>
              <h3 class="card-title">平台分布</h3>
              <span class="card-sub"><em>用户来源构成</em></span>
            </div>
          </div>
          <div ref="pieChartRef" class="chart pie-chart"></div>
        </div>
      </div>
    </section>

    <section class="bottom-section">
      <div class="bottom-main">
        <div class="std-section-head">
          <span class="std-section-num">III.</span>
          <h2 class="std-section-title">任务量统计</h2>
        </div>
        <div class="chart-card">
          <div class="card-head">
            <div>
              <h3 class="card-title">生成任务量</h3>
              <span class="card-sub"><em>近 7 天任务趋势</em></span>
            </div>
            <button class="card-link" @click="router.push('/tasks')">
              任务审计 <el-icon><ArrowRight /></el-icon>
            </button>
          </div>
          <div ref="barChartRef" class="chart bar-chart"></div>
        </div>
      </div>
      <aside class="bottom-side">
        <div class="std-section-head">
          <span class="std-section-num">IV.</span>
          <h2 class="std-section-title">快捷入口</h2>
        </div>
        <div class="quick-card">
          <div class="quick-list">
            <div
              v-for="(action, idx) in quickActions"
              :key="action.name"
              class="quick-item"
              @click="goTo(action.path)"
            >
              <span class="quick-idx">{{ String(idx + 1).padStart(2, '0') }}</span>
              <div class="quick-info">
                <span class="quick-name">{{ action.name }}</span>
                <span class="quick-desc">{{ action.desc }}</span>
              </div>
              <el-icon class="quick-arrow"><ArrowRight /></el-icon>
            </div>
          </div>
        </div>
      </aside>
    </section>
  </div>
</template>

<style scoped>
.dashboard {
  max-width: 100%;
}

/* ========== Page Head 右侧今日概览 ========== */
.hero-highlight {
  text-align: right;
  position: relative;
  padding: 8px 0;
}

.highlight-label {
  display: block;
  font-size: 10px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
  letter-spacing: 0.15em;
  text-transform: none;
  margin-bottom: 8px;
  font-style: normal;
}

.highlight-value {
  display: block;
  font-size: 48px;
  font-weight: 700;
  color: var(--ds-text);
  line-height: 1;
  font-family: var(--ds-font-display);
  letter-spacing: -0.02em;
}

.highlight-desc {
  display: block;
  font-size: 12px;
  color: var(--ds-text-secondary);
  margin-top: 8px;
  font-style: normal;
}

.highlight-rule {
  position: absolute;
  right: 0;
  bottom: 0;
  width: 60px;
  height: 3px;
  background: var(--ds-primary);
}

.std-page-lede strong {
  color: var(--ds-text);
  font-weight: 600;
}

/* ========== Section Head 局部调整 ========== */
.stats-section .std-section-head,
.chart-section .std-section-head,
.bottom-main .std-section-head,
.bottom-side .std-section-head {
  margin-bottom: 20px;
}

/* ========== Stats ========== */
.stats-section {
  margin-bottom: 20px;
}

.stat-card {
  background: var(--ds-bg-elevated);
  padding: 20px 24px;
  cursor: pointer;
  transition: all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1);
  position: relative;
  overflow: hidden;
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
  box-shadow: var(--ds-shadow-card);
}

.stat-card:hover {
  transform: translateY(-3px);
  box-shadow: var(--ds-shadow-hover);
  border-color: rgba(212, 168, 87, 0.3);
}

.stat-card:hover .stat-rule {
  width: 100%;
  background: linear-gradient(90deg, var(--ds-primary) 0%, var(--ds-primary-light) 100%);
}

.stat-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 18px;
}

.stat-number {
  font-size: 11px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
  letter-spacing: 0.1em;
  font-family: var(--ds-font-display);
}

.stat-icon {
  font-size: 18px;
  color: var(--ds-text-secondary);
  transition: color 0.2s ease;
}

.stat-card:hover .stat-icon {
  color: var(--ds-primary);
}

.stat-value-wrap {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 14px;
}

.stat-value {
  font-size: 32px;
  font-weight: 700;
  color: var(--ds-text);
  line-height: 1;
  font-family: var(--ds-font-display);
  letter-spacing: -0.02em;
  font-variant-numeric: tabular-nums;
}

.stat-trend {
  font-size: 11px;
  font-weight: 600;
  padding: 3px 8px;
  font-family: var(--ds-font-body);
  letter-spacing: 0.02em;
  flex-shrink: 0;
}

.stat-trend.up {
  color: var(--ds-success);
  background: rgba(45, 122, 79, 0.08);
}

.stat-trend.down {
  color: var(--ds-danger);
  background: rgba(192, 74, 58, 0.08);
}

.stat-bottom {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.stat-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  font-family: var(--ds-font-display);
}

.stat-desc {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  font-style: normal;
}

.stat-rule {
  position: absolute;
  left: 0;
  bottom: 0;
  width: 40px;
  height: 3px;
  background: linear-gradient(90deg, var(--ds-primary) 0%, var(--ds-primary-light) 100%);
  transition: all 0.3s ease;
  border-radius: 0 3px 3px 0;
}

/* ========== Chart Section ========== */
.chart-section {
  margin-bottom: 20px;
}

.chart-card {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  padding: 20px 24px;
  border-radius: var(--ds-radius);
  box-shadow: var(--ds-shadow-card);
  transition: all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1);
}

.chart-card:hover {
  box-shadow: var(--ds-shadow-hover);
  transform: translateY(-2px);
}

.card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 18px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--ds-border-light);
}

.card-title {
  font-size: 17px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 4px 0;
  font-family: var(--ds-font-display);
  letter-spacing: -0.01em;
}

.card-sub {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  display: block;
}

.card-sub em {
  font-style: normal;
}

.card-link {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 0;
  border: none;
  background: transparent;
  color: var(--ds-text);
  cursor: pointer;
  font-size: 12px;
  font-weight: 500;
  font-family: var(--ds-font-body);
  text-decoration: underline;
  text-underline-offset: 4px;
  text-decoration-thickness: 1px;
  transition: color 0.15s ease;
}

.card-link:hover {
  color: var(--ds-primary);
}

.card-link .el-icon {
  font-size: 12px;
}

.chart {
  width: 100%;
}

.line-chart {
  height: 300px;
}

.pie-chart {
  height: 280px;
}

.bar-chart {
  height: 260px;
}

/* ========== Bottom Section ========== */
.bottom-section {
  display: flex;
  gap: 20px;
}

.bottom-main {
  flex: 1;
  min-width: 0;
}

.bottom-side {
  flex: 0 0 320px;
}

.quick-card {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
  box-shadow: var(--ds-shadow-card);
  overflow: hidden;
}

.quick-list {
  display: flex;
  flex-direction: column;
}

.quick-item {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px 20px;
  cursor: pointer;
  transition: all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1);
  border-bottom: 1px solid var(--ds-border-light);
  position: relative;
}

.quick-item:last-child {
  border-bottom: none;
}

.quick-item:hover {
  background: rgba(212, 168, 87, 0.06);
  padding-left: 24px;
}

.quick-item:hover .quick-arrow {
  opacity: 1;
  transform: translateX(0);
  color: var(--ds-primary);
}

.quick-idx {
  font-size: 11px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
  font-family: var(--ds-font-display);
  letter-spacing: 0.05em;
  flex-shrink: 0;
  width: 24px;
}

.quick-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.quick-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  font-family: var(--ds-font-display);
  line-height: 1.3;
}

.quick-desc {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  font-style: normal;
  line-height: 1.2;
}

.quick-arrow {
  color: var(--ds-text-tertiary);
  font-size: 13px;
  opacity: 0;
  transform: translateX(-6px);
  transition: all 0.2s ease;
  flex-shrink: 0;
}

/* ========== Responsive ========== */
@media (max-width: 1200px) {
  .std-stat-row {
    grid-template-columns: repeat(2, 1fr);
  }
  .std-chart-grid {
    grid-template-columns: 1fr;
  }
  .bottom-side {
    flex: 0 0 280px;
  }
}

@media (max-width: 992px) {
  .std-page-head {
    flex-direction: column;
    align-items: stretch;
    gap: 18px;
  }
  .hero-highlight {
    text-align: left;
  }
  .highlight-rule {
    left: 0;
    right: auto;
  }
  .bottom-section {
    flex-direction: column;
  }
  .bottom-side {
    flex: none;
  }
}

@media (max-width: 640px) {
  .highlight-value {
    font-size: 36px;
  }
  .std-stat-row {
    grid-template-columns: 1fr;
  }
  .stat-value {
    font-size: 28px;
  }
}
</style>
