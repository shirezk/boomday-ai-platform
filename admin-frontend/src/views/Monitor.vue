<script setup>
import { ref, reactive, onMounted, onBeforeUnmount } from 'vue'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import {
  getModelHealth,
  getQueueMonitor,
  getResponseTime,
  triggerHealthCheck
} from '../api/monitor'

const stats = reactive({
  pending: 0,
  successToday: 0,
  failed: 0
})

const models = ref([])
const loadingModels = ref(false)
const healthChecking = ref(false)

const responseChartRef = ref()
const queueChartRef = ref()
let responseChart = null
let queueChart = null

// ECharts 暖金梯度色板
const CHART_PALETTE = ['#d4a857', '#b89042', '#e0bc7a', '#e8cf95', '#f0dfb0', '#f5e8c5']

function statusOf(m) {
  const s = String(m.status || m.healthStatus || m.health || '').toLowerCase()
  if (s === 'healthy') return 'healthy'
  if (s === 'unhealthy') return 'unhealthy'
  return 'unknown'
}

function statusColor(status) {
  const s = statusOf({ status })
  if (s === 'healthy') return '#22c55e'
  if (s === 'unhealthy') return '#ef4444'
  return '#9ca3af'
}

function statusText(m) {
  const s = statusOf(m)
  if (s === 'healthy') return '健康'
  if (s === 'unhealthy') return '异常'
  return '未知'
}

function toDate(val) {
  if (!val) return null
  if (Array.isArray(val)) {
    const [y, mo, d, h = 0, mi = 0, s = 0] = val
    return new Date(y, mo - 1, d, h, mi, s)
  }
  const date = new Date(String(val).replace('T', ' ').replace(/-/g, '/'))
  return isNaN(date.getTime()) ? null : date
}

function formatAbsoluteTime(val) {
  const date = toDate(val)
  if (!date) return '-'
  const pad = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

function formatTime(val) {
  const date = toDate(val)
  if (!date) return '-'
  const now = new Date()
  const diffMs = now.getTime() - date.getTime()
  const diffSec = Math.floor(diffMs / 1000)
  const diffMin = Math.floor(diffSec / 60)
  const diffHour = Math.floor(diffMin / 60)
  const diffDay = Math.floor(diffHour / 24)

  if (diffSec < 0) return formatAbsoluteTime(val)
  if (diffSec < 60) return '刚刚'
  if (diffMin < 60) return `${diffMin} 分钟前`
  if (diffHour < 24) return `${diffHour} 小时前`
  if (diffDay < 30) return `${diffDay} 天前`
  return formatAbsoluteTime(val)
}

async function loadModels() {
  loadingModels.value = true
  try {
    const res = await getModelHealth()
    models.value = res.data || []
  } catch (e) {
    // ignore
  } finally {
    loadingModels.value = false
  }
}

async function handleHealthCheck() {
  healthChecking.value = true
  try {
    const res = await triggerHealthCheck()
    const results = Array.isArray(res.data) ? res.data : res.data ? [res.data] : []
    ElMessage.success(`模型探活完成, 共检测 ${results.length} 个`)
    await loadModels()
  } catch (e) {
    // ignore
  } finally {
    healthChecking.value = false
  }
}

async function loadQueue() {
  try {
    const res = await getQueueMonitor()
    const data = res.data || {}
    stats.pending = data.pending || 0
    stats.successToday = data.successToday || 0
    stats.failed = data.failed || 0
    renderQueueChart(data.trendDates || [], data.trendCounts || [])
  } catch (e) {
    // ignore
  }
}

async function loadResponseTime() {
  try {
    const res = await getResponseTime()
    const data = res.data || {}
    renderResponseChart(data.dates || [], data.avgTimes || [])
  } catch (e) {
    // ignore
  }
}

function renderResponseChart(dates, avgTimes) {
  if (!responseChart) return
  responseChart.setOption({
    color: CHART_PALETTE,
    tooltip: { trigger: 'axis' },
    grid: { left: 55, right: 20, top: 40, bottom: 40 },
    xAxis: { type: 'category', data: dates, boundaryGap: false },
    yAxis: { type: 'value', name: 'ms' },
    series: [
      {
        name: '平均响应时间',
        type: 'line',
        smooth: true,
        data: avgTimes,
        itemStyle: { color: CHART_PALETTE[0] },
        lineStyle: { width: 3, color: CHART_PALETTE[0] },
        areaStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(212, 168, 87, 0.35)' },
            { offset: 1, color: 'rgba(212, 168, 87, 0.02)' }
          ])
        }
      }
    ]
  })
}

function renderQueueChart(trendDates, trendCounts) {
  if (!queueChart) return
  queueChart.setOption({
    color: CHART_PALETTE,
    tooltip: { trigger: 'axis' },
    grid: { left: 55, right: 20, top: 40, bottom: 40 },
    xAxis: { type: 'category', data: trendDates },
    yAxis: { type: 'value', name: '任务量' },
    series: [
      {
        name: '队列任务量',
        type: 'bar',
        data: trendCounts,
        barWidth: '50%',
        itemStyle: {
          borderRadius: [6, 6, 0, 0],
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: CHART_PALETTE[0] },
            { offset: 1, color: CHART_PALETTE[2] }
          ])
        }
      }
    ]
  })
}

function handleResize() {
  responseChart && responseChart.resize()
  queueChart && queueChart.resize()
}

onMounted(() => {
  if (responseChartRef.value) {
    responseChart = echarts.init(responseChartRef.value)
  }
  if (queueChartRef.value) {
    queueChart = echarts.init(queueChartRef.value)
  }
  window.addEventListener('resize', handleResize)
  loadModels()
  loadQueue()
  loadResponseTime()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  responseChart && responseChart.dispose()
  queueChart && queueChart.dispose()
  responseChart = null
  queueChart = null
})
</script>

<template>
  <div class="monitor-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">System Monitor</span>
        <h1 class="std-page-title">系统监控</h1>
        <p class="std-page-lede">
          实时追踪系统运行状态与性能指标 — 模型健康、队列任务与响应趋势一览
        </p>
      </div>
      <div class="std-page-head-right">
        <el-button
          type="primary"
          :loading="healthChecking"
          :disabled="loadingModels"
          @click="handleHealthCheck"
        >
          手动检测
        </el-button>
      </div>
    </header>

    <div class="std-page-body">
      <section class="std-stat-row">
        <div class="std-stat-card">
          <span class="std-stat-label">待执行任务</span>
          <span class="std-stat-value">{{ stats.pending }}</span>
          <span class="std-stat-caption">队列中等待处理</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">今日成功</span>
          <span class="std-stat-value">{{ stats.successToday }}</span>
          <span class="std-stat-caption">本日成功任务数</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">失败任务</span>
          <span class="std-stat-value std-stat-accent">{{ stats.failed }}</span>
          <span class="std-stat-caption">需关注的失败量</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">模型总数</span>
          <span class="std-stat-value">{{ models.length }}</span>
          <span class="std-stat-caption">已接入模型数量</span>
        </div>
      </section>

      <section class="std-section">
        <div class="std-section-head">
          <span class="std-section-num">I.</span>
          <h2 class="std-section-title">模型健康状态</h2>
        </div>
        <div v-loading="loadingModels || healthChecking" class="std-section-body">
          <div class="model-grid">
            <div
              v-for="m in models"
              :key="(m.id || m.name) + (m.provider || '')"
              class="model-card"
            >
              <div class="model-head">
                <span class="model-name">{{ m.name || m.modelName || '-' }}</span>
                <span class="status-dot" :style="{ background: statusColor(statusOf(m)) }"></span>
              </div>
              <div class="model-row">
                <span class="model-label">服务商</span>
                <span class="model-value">{{ m.provider || '-' }}</span>
              </div>
              <div class="model-row">
                <span class="model-label">类型</span>
                <span class="model-value">{{ m.type || m.modelType || '-' }}</span>
              </div>
              <div class="model-row">
                <span class="model-label">状态</span>
                <span class="model-value" :style="{ color: statusColor(statusOf(m)) }">{{
                  statusText(m)
                }}</span>
              </div>
              <div class="model-row">
                <span class="model-label">最近检查</span>
                <span
                  class="model-value"
                  :title="formatAbsoluteTime(m.lastHealthTime || m.lastCheckTime || m.checkTime)"
                  >{{ formatTime(m.lastHealthTime || m.lastCheckTime || m.checkTime) }}</span
                >
              </div>
            </div>
          </div>
          <el-empty v-if="!loadingModels && !models.length" description="暂无模型数据" />
        </div>
      </section>

      <section class="std-section">
        <div class="std-section-head">
          <span class="std-section-num">II.</span>
          <h2 class="std-section-title">性能趋势</h2>
        </div>
        <div class="std-section-body">
          <div class="std-chart-grid">
            <div class="chart-card">
              <div class="chart-title">接口响应时间趋势</div>
              <div ref="responseChartRef" class="chart-container"></div>
            </div>
            <div class="chart-card">
              <div class="chart-title">队列任务量趋势</div>
              <div ref="queueChartRef" class="chart-container"></div>
            </div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.monitor-page {
  max-width: 100%;
}

.std-stat-accent {
  color: var(--ds-danger);
}

.model-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 16px;
}

.model-card {
  border: 1px solid var(--ds-border-light);
  border-radius: var(--ds-radius-sm);
  padding: 18px 20px;
  background: var(--ds-bg-elevated);
  transition: var(--ds-transition);
}

.model-card:hover {
  border-color: rgba(212, 168, 87, 0.3);
  box-shadow: var(--ds-shadow-card);
  transform: translateY(-1px);
}

.model-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--ds-border-light);
}

.model-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  font-family: var(--ds-font-display);
}

.status-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  flex-shrink: 0;
}

.model-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 13px;
  line-height: 24px;
}

.model-label {
  color: var(--ds-text-tertiary);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.08em;
  text-transform: none;
}

.model-value {
  color: var(--ds-text);
  font-weight: 500;
  font-size: 13px;
  text-align: right;
  max-width: 60%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chart-card {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border-light);
  border-radius: var(--ds-radius);
  display: flex;
  flex-direction: column;
  box-shadow: var(--ds-shadow-card);
  overflow: hidden;
}

.chart-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  padding: 16px 20px;
  border-bottom: 1px solid var(--ds-border-light);
  font-family: var(--ds-font-display);
}

.chart-container {
  width: 100%;
  height: 320px;
  padding: 12px;
  box-sizing: border-box;
}

@media (max-width: 768px) {
  .model-grid {
    grid-template-columns: 1fr;
  }

  .chart-container {
    height: 260px;
  }
}

@media (max-width: 480px) {
  .chart-container {
    height: 220px;
  }
}
</style>
