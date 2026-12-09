<script setup>
import { ref, onMounted, onBeforeUnmount, nextTick, watch } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import {
  getFinanceOverview,
  getFinanceRevenue,
  getFinanceCost,
  getFinanceProfit,
  exportFinanceBill
} from '../../api/finance'

// 日期范围
const dateRange = ref([])
const activeTab = ref('revenue')
const loading = ref(false)

// 顶部统计卡片（全部来自后端真实数据）
const stats = ref({ totalIncome: 0, todayIncome: 0, creditsConsumed: 0, totalOrderCount: 0, todayOrderCount: 0 })
const recentOrders = ref([])

// 收入数据
const revenueData = ref({ labels: [], values: [], total: 0, details: [] })
// 成本数据
const costData = ref({ items: [], total: 0 })
// 毛利数据
const profitData = ref({
  labels: [],
  revenues: [],
  costs: [],
  profits: [],
  totalRevenue: 0,
  totalCost: 0,
  totalProfit: 0
})

// 图表引用
const revenueChartRef = ref(null)
const costChartRef = ref(null)
const profitChartRef = ref(null)
let revenueChart = null
let costChart = null
let profitChart = null

const chartColors = ['#d4a857', '#b89042', '#e0bc7a', '#e8cf95', '#f0dfb0', '#f5e8c5']

function buildParams() {
  const params = {}
  if (dateRange.value && dateRange.value.length === 2) {
    params.startDate = dateRange.value[0]
    params.endDate = dateRange.value[1]
  }
  return params
}

async function fetchOverview() {
  try {
    const res = await getFinanceOverview()
    const data = res.data || {}
    stats.value = {
      totalIncome: data.totalIncome || 0,
      todayIncome: data.todayIncome || 0,
      creditsConsumed: data.creditsConsumed || 0,
      totalOrderCount: data.totalOrderCount || 0,
      todayOrderCount: data.todayOrderCount || 0
    }
    recentOrders.value = data.recentOrders || []
  } catch (e) {
    console.error('获取财务概览失败', e)
  }
}

async function fetchRevenue() {
  loading.value = true
  try {
    const params = { ...buildParams(), granularity: 'month' }
    const res = await getFinanceRevenue(params)
    revenueData.value = res.data || { labels: [], values: [], total: 0, details: [] }
    await nextTick()
    renderRevenueChart()
  } catch (e) {
    console.error('获取收入数据失败', e)
    revenueData.value = { labels: [], values: [], total: 0, details: [] }
  } finally {
    loading.value = false
  }
}

async function fetchCost() {
  loading.value = true
  try {
    const res = await getFinanceCost(buildParams())
    if (res.data) {
      costData.value = res.data
      await nextTick()
      renderCostChart()
    }
  } catch (e) {
    console.error('获取成本数据失败', e)
  } finally {
    loading.value = false
  }
}

async function fetchProfit() {
  loading.value = true
  try {
    const res = await getFinanceProfit(buildParams())
    if (res.data) {
      profitData.value = res.data
      await nextTick()
      renderProfitChart()
    }
  } catch (e) {
    console.error('获取毛利数据失败', e)
  } finally {
    loading.value = false
  }
}

function renderRevenueChart() {
  if (!revenueChartRef.value) return
  if (!revenueChart) revenueChart = echarts.init(revenueChartRef.value)
  revenueChart.setOption({
    color: chartColors,
    title: { text: '月度收入(元)', left: 'center', textStyle: { fontSize: 15, fontWeight: 600 } },
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: '3%', right: '4%', bottom: '10%', top: '20%', containLabel: true },
    xAxis: { type: 'category', data: revenueData.value.labels || [] },
    yAxis: { type: 'value', minInterval: 1 },
    series: [
      {
        name: '收入',
        type: 'bar',
        barWidth: '45%',
        itemStyle: { color: '#d4a857', borderRadius: [6, 6, 0, 0] },
        data: revenueData.value.values || []
      }
    ]
  })
}

function renderCostChart() {
  if (!costChartRef.value) return
  if (!costChart) costChart = echarts.init(costChartRef.value)
  const items = costData.value.items || []
  const pieData = items.map((item) => ({ name: item.module, value: item.cost }))
  costChart.setOption({
    color: chartColors,
    title: { text: '模块成本占比', left: 'center', textStyle: { fontSize: 15, fontWeight: 600 } },
    tooltip: { trigger: 'item', formatter: '{b}: {c} ({d}%)' },
    legend: { bottom: 0, type: 'scroll' },
    series: [
      {
        name: '成本',
        type: 'pie',
        radius: ['40%', '68%'],
        center: ['50%', '48%'],
        avoidLabelOverlap: true,
        itemStyle: { borderRadius: 6, borderColor: '#fff', borderWidth: 2 },
        label: { show: true, formatter: '{b}: {c}' },
        labelLine: { show: true },
        data: pieData
      }
    ]
  })
}

function renderProfitChart() {
  if (!profitChartRef.value) return
  if (!profitChart) profitChart = echarts.init(profitChartRef.value)
  profitChart.setOption({
    color: ['#d4a857', '#b89042', '#e0bc7a'],
    title: {
      text: '收入 vs 成本 vs 毛利',
      left: 'center',
      textStyle: { fontSize: 15, fontWeight: 600 }
    },
    tooltip: { trigger: 'axis' },
    legend: { bottom: 0, data: ['收入', '成本', '毛利'] },
    grid: { left: '3%', right: '4%', bottom: '15%', top: '20%', containLabel: true },
    xAxis: { type: 'category', boundaryGap: false, data: profitData.value.labels || [] },
    yAxis: { type: 'value', minInterval: 1 },
    series: [
      { name: '收入', type: 'line', smooth: true, data: profitData.value.revenues || [] },
      { name: '成本', type: 'line', smooth: true, data: profitData.value.costs || [] },
      { name: '毛利', type: 'line', smooth: true, data: profitData.value.profits || [] }
    ]
  })
}

async function handleTabChange() {
  await nextTick()
  if (activeTab.value === 'revenue') {
    if (!revenueData.value.labels.length) {
      await fetchRevenue()
    } else {
      renderRevenueChart()
    }
  } else if (activeTab.value === 'cost') {
    if (!costData.value.items.length) {
      await fetchCost()
    } else {
      renderCostChart()
    }
  } else if (activeTab.value === 'profit') {
    if (!profitData.value.labels.length) {
      await fetchProfit()
    } else {
      renderProfitChart()
    }
  }
}

async function handleQuery() {
  await fetchOverview()
  if (activeTab.value === 'revenue') {
    await fetchRevenue()
  } else if (activeTab.value === 'cost') {
    await fetchCost()
  } else {
    await fetchProfit()
  }
}

async function handleExport() {
  try {
    const blob = await exportFinanceBill(buildParams())
    const url = window.URL.createObjectURL(new Blob([blob]))
    const link = document.createElement('a')
    link.href = url
    link.download = `billing_${new Date().toISOString().slice(0, 10)}.csv`
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    window.URL.revokeObjectURL(url)
    ElMessage.success('导出成功')
  } catch (e) {
    ElMessage.error('导出失败')
    console.error(e)
  }
}

function handleResize() {
  revenueChart && revenueChart.resize()
  costChart && costChart.resize()
  profitChart && profitChart.resize()
}

watch(activeTab, handleTabChange)

onMounted(async () => {
  await nextTick()
  await fetchOverview()
  await fetchRevenue()
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  revenueChart && revenueChart.dispose()
  costChart && costChart.dispose()
  profitChart && profitChart.dispose()
})
</script>

<template>
  <div v-loading="loading" class="finance-center std-page">
    <div class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">FINANCE CENTER</span>
        <h1 class="std-page-title">财务中心</h1>
        <p class="std-page-lede">平台收入与积分流水管理</p>
      </div>
      <div class="std-page-head-right">
        <el-button type="primary" plain @click="handleExport">
          <el-icon><Download /></el-icon>
          <span style="margin-left: 4px">导出账单</span>
        </el-button>
      </div>
    </div>

    <div class="std-stat-row">
      <div class="std-stat-card">
        <span class="std-stat-label">总收入</span>
        <span class="std-stat-value">¥{{ Number(stats.totalIncome).toFixed(2) }}</span>
        <span class="std-stat-sub">累计 {{ stats.totalOrderCount }} 笔已支付订单</span>
      </div>
      <div class="std-stat-card">
        <span class="std-stat-label">今日收入</span>
        <span class="std-stat-value">¥{{ Number(stats.todayIncome).toFixed(2) }}</span>
        <span class="std-stat-sub">今日 {{ stats.todayOrderCount }} 笔已支付订单</span>
      </div>
      <div class="std-stat-card">
        <span class="std-stat-label">积分消耗量</span>
        <span class="std-stat-value">{{ stats.creditsConsumed }}</span>
        <span class="std-stat-sub">累计模型调用消耗积分</span>
      </div>
    </div>

    <div class="std-filter-bar finance-filter">
      <div class="std-filter-bar-fields">
        <span class="std-filter-label">日期范围</span>
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          value-format="YYYY-MM-DD"
          style="width: 280px"
        />
        <el-button type="primary" @click="handleQuery">查询</el-button>
      </div>
      <div class="std-filter-bar-actions">
        <span class="filter-overview-text">数据概览</span>
      </div>
    </div>

    <div class="std-table-card">
      <div class="std-table-head">
        <span class="std-table-title">数据分析</span>
        <div class="std-table-head-right"></div>
      </div>

      <el-tabs v-model="activeTab" class="page-tabs">
        <el-tab-pane label="收支明细" name="revenue">
          <div class="summary-row">
            <div class="summary-item">
              <div class="summary-label">总收入(元)</div>
              <div class="summary-value primary">{{ revenueData.total || 0 }}</div>
            </div>
            <div class="summary-item">
              <div class="summary-label">统计月份</div>
              <div class="summary-value">{{ (revenueData.labels || []).length }}</div>
            </div>
          </div>
          <div class="std-chart-grid chart-wrap">
            <div ref="revenueChartRef" class="chart-box"></div>
            <div v-if="!(revenueData.labels || []).length" class="chart-empty">
              <el-empty description="所选时间范围内暂无收入数据" :image-size="80" />
            </div>
          </div>
          <div class="section-title">
            <span class="section-label">I.</span>
            <span class="section-text">月度明细</span>
          </div>
          <el-table :data="revenueData.details || []" style="width: 100%">
            <el-table-column prop="period" label="月份" />
            <el-table-column prop="amount" label="充值金额(元)" />
          </el-table>
          <div class="section-title">
            <span class="section-label">II.</span>
            <span class="section-text">最近充值记录</span>
          </div>
          <el-table v-if="recentOrders.length" :data="recentOrders" style="width: 100%">
            <el-table-column prop="orderNo" label="订单号" min-width="180" />
            <el-table-column prop="username" label="用户名" min-width="120" />
            <el-table-column prop="planName" label="套餐" min-width="140" />
            <el-table-column prop="credits" label="积分" min-width="100" />
            <el-table-column label="金额(元)" min-width="110">
              <template #default="{ row }">¥{{ Number(row.amount || 0).toFixed(2) }}</template>
            </el-table-column>
            <el-table-column prop="payMethod" label="支付方式" min-width="110" />
            <el-table-column prop="paidAt" label="支付时间" min-width="170" />
          </el-table>
          <el-empty v-else description="暂无已支付订单" :image-size="80" />
        </el-tab-pane>

        <el-tab-pane label="积分流水" name="cost">
          <div class="summary-row">
            <div class="summary-item">
              <div class="summary-label">总成本(积分)</div>
              <div class="summary-value danger">{{ costData.total || 0 }}</div>
            </div>
            <div class="summary-item">
              <div class="summary-label">模块数</div>
              <div class="summary-value">{{ (costData.items || []).length }}</div>
            </div>
          </div>
          <div class="std-chart-grid chart-wrap">
            <div ref="costChartRef" class="chart-box"></div>
            <div v-if="!(costData.items || []).length" class="chart-empty">
              <el-empty description="所选时间范围内暂无成本数据" :image-size="80" />
            </div>
          </div>
          <div class="section-title">
            <span class="section-label">I.</span>
            <span class="section-text">模块成本明细</span>
          </div>
          <el-table :data="costData.items || []" style="width: 100%">
            <el-table-column prop="module" label="模块" />
            <el-table-column prop="cost" label="消耗成本(积分)" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="毛利分析" name="profit">
          <div class="summary-row">
            <div class="summary-item">
              <div class="summary-label">总收入(元)</div>
              <div class="summary-value primary">{{ profitData.totalRevenue || 0 }}</div>
            </div>
            <div class="summary-item">
              <div class="summary-label">总成本(元)</div>
              <div class="summary-value danger">{{ profitData.totalCost || 0 }}</div>
            </div>
            <div class="summary-item">
              <div class="summary-label">总毛利(元)</div>
              <div class="summary-value success">{{ profitData.totalProfit || 0 }}</div>
            </div>
          </div>
          <div class="std-chart-grid chart-wrap">
            <div ref="profitChartRef" class="chart-box"></div>
            <div v-if="!(profitData.labels || []).length" class="chart-empty">
              <el-empty description="所选时间范围内暂无毛利数据" :image-size="80" />
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<style scoped>
.finance-center {
  max-width: 100%;
}

.finance-filter {
  margin-bottom: 20px;
}

.std-stat-sub {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.filter-overview-text {
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: var(--ds-text-tertiary);
  font-family: var(--ds-font-body);
}

.page-tabs {
  padding: 0 24px 24px;
}

.page-tabs :deep(.el-tabs__header) {
  margin: 0 0 24px 0;
}

.page-tabs :deep(.el-tab-pane) {
  padding-top: 8px;
}

.summary-row {
  display: flex;
  gap: 20px;
  margin-bottom: 20px;
  flex-wrap: wrap;
}

.summary-item {
  background: var(--ds-bg);
  border: 1px solid var(--ds-border-light);
  padding: 20px 24px;
  min-width: 180px;
  flex: 1;
}

.summary-label {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.12em;
  text-transform: none;
  color: var(--ds-text-tertiary);
  margin-bottom: 8px;
  font-family: var(--ds-font-body);
}

.summary-value {
  font-size: 32px;
  font-weight: 700;
  color: var(--ds-text);
  font-family: var(--ds-font-display);
  line-height: 1.1;
  letter-spacing: -0.02em;
  font-variant-numeric: tabular-nums;
}

.summary-value.primary {
  color: var(--ds-primary);
}

.summary-value.danger {
  color: var(--ds-danger);
}

.summary-value.success {
  color: var(--ds-success);
}

.chart-box {
  width: 100%;
  height: 360px;
}

.chart-wrap {
  position: relative;
  margin-bottom: 24px;
  padding: 20px 24px;
  border: 1px solid var(--ds-border-light);
  background: #fff;
  grid-template-columns: 1fr;
}

.chart-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #ffffff;
  z-index: 1;
}

.section-title {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 16px;
  margin-top: 24px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--ds-border-light);
}

.section-label {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-primary);
  font-family: var(--ds-font-display);
  font-style: normal;
}

.section-text {
  font-size: 18px;
  font-weight: 600;
  color: var(--ds-text);
  font-family: var(--ds-font-display);
  letter-spacing: -0.01em;
}

@media (max-width: 768px) {
  .summary-row {
    gap: 12px;
  }

  .summary-item {
    min-width: 140px;
    padding: 16px;
  }

  .summary-value {
    font-size: 24px;
  }

  .chart-wrap {
    padding: 16px;
  }

  .chart-box {
    height: 280px;
  }

  .page-tabs {
    padding: 0 16px 16px;
  }
}

@media (max-width: 480px) {
  .summary-row {
    flex-direction: column;
  }

  .summary-item {
    width: 100%;
  }
}
</style>
