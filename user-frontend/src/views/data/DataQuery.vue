<script setup>
import { onMounted, onBeforeUnmount, computed, reactive, ref, watch, nextTick } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Clock } from '@element-plus/icons-vue'
import * as echarts from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import {
  TitleComponent,
  TooltipComponent,
  GridComponent,
  LegendComponent
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import {
  listDataSources,
  naturalLanguageQuery,
  executeSql,
  saveAsReport,
  listQueries
} from '../../api/data'
import { estimatePointsByFeature } from '../../api/points'
import { getPoints } from '../../api/generate'
import { getPrefillParams } from '../../utils/prefill'
import PointsEstimate from '../../components/PointsEstimate.vue'

echarts.use([
  BarChart,
  LineChart,
  PieChart,
  TitleComponent,
  TooltipComponent,
  GridComponent,
  LegendComponent,
  CanvasRenderer
])

const route = useRoute()

const loading = ref(false)
const sources = ref([])
const sourceId = ref(null)
const question = ref('')
const result = ref(null)
const chartType = ref('table')
const sqlCopied = ref(false)
const points = ref(null)
const featureCost = ref(0)
const featureEnabled = ref(true)

const chartRef = ref(null)
let chartInstance = null

const fetchSources = async () => {
  try {
    sources.value = await listDataSources()
    if (sources.value.length > 0 && !sourceId.value) {
      sourceId.value = sources.value[0].id
    }
  } catch (e) {
    sources.value = []
  }
}

const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('data_query')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

const handleQuery = async () => {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!sourceId.value) {
    ElMessage.warning('请先选择数据源')
    return
  }
  if (!question.value.trim()) {
    ElMessage.warning('请输入自然语言问题')
    return
  }
  loading.value = true
  result.value = null
  try {
    const res = await naturalLanguageQuery({
      dataSourceId: sourceId.value,
      naturalLanguage: question.value
    })
    result.value = res
    chartType.value = res.chartType || 'table'
    await nextTick()
    renderChart()
    ElMessage.success(`查询完成，返回 ${res.rowCount || 0} 条数据`)
    fetchHistory()
  } catch (e) {
  } finally {
    loading.value = false
  }
}

/* ========== 图表渲染 ========== */
const renderChart = () => {
  if (!result.value || chartType.value === 'table') {
    disposeChart()
    return
  }
  if (!chartRef.value) return
  if (!chartInstance) {
    chartInstance = echarts.init(chartRef.value)
  }
  const { columns, rows } = result.value
  if (!columns || !rows || rows.length === 0) {
    disposeChart()
    return
  }

  // 第一列作为维度（X轴/名称），其余列作为数值
  const dimCol = columns[0]
  const valCols = columns.slice(1)
  const dims = rows.map((r) => String(r[dimCol] ?? ''))

  let option = {}
  if (chartType.value === 'pie') {
    const valCol = valCols[0] || columns[1] || columns[0]
    option = {
      tooltip: { trigger: 'item' },
      legend: { top: 'bottom' },
      series: [
        {
          type: 'pie',
          radius: ['40%', '70%'],
          data: rows.map((r) => ({ name: String(r[dimCol] ?? ''), value: Number(r[valCol]) || 0 })),
          label: { formatter: '{b}: {d}%' }
        }
      ]
    }
  } else {
    const series = valCols.map((col) => ({
      name: col,
      type: chartType.value === 'bar' ? 'bar' : 'line',
      smooth: chartType.value === 'line',
      data: rows.map((r) => Number(r[col]) || 0)
    }))
    option = {
      tooltip: { trigger: 'axis' },
      legend: { top: 'top' },
      grid: { left: '3%', right: '4%', bottom: '3%', containLabel: true },
      xAxis: { type: 'category', data: dims, axisLabel: { rotate: dims.length > 8 ? 30 : 0 } },
      yAxis: { type: 'value' },
      series
    }
  }
  chartInstance.setOption(option, true)
}

const disposeChart = () => {
  if (chartInstance) {
    chartInstance.dispose()
    chartInstance = null
  }
}

const handleResize = () => {
  if (chartInstance) chartInstance.resize()
}

watch(chartType, () => {
  nextTick(() => renderChart())
})

/* ========== 复制 SQL ========== */
const copySql = async () => {
  if (!result.value?.sql) return
  try {
    await navigator.clipboard.writeText(result.value.sql)
    sqlCopied.value = true
    ElMessage.success('SQL 已复制')
    setTimeout(() => {
      sqlCopied.value = false
    }, 2000)
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败')
    }
  }
}

/* ========== 导出 CSV ========== */
const exportCsv = () => {
  if (!result.value || !result.value.columns || !result.value.rows) {
    ElMessage.warning('暂无数据可导出')
    return
  }
  const { columns, rows } = result.value
  const header = columns.map((c) => `"${c}"`).join(',')
  const lines = rows.map((r) =>
    columns
      .map((c) => {
        const v = r[c]
        if (v === null || v === undefined) return ''
        const s = String(v)
        return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s
      })
      .join(',')
  )
  const csv = '\ufeff' + [header, ...lines].join('\n')
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `query_result_${Date.now()}.csv`
  a.click()
  URL.revokeObjectURL(url)
  ElMessage.success('CSV 导出成功')
}

/* ========== 保存为报表 ========== */
const handleSaveReport = async () => {
  if (!result.value?.queryId) return
  try {
    await saveAsReport(result.value.queryId)
    ElMessage.success('已保存为报表')
    fetchHistory()
  } catch (e) {}
}

/* ========== 查询历史 ========== */
const historyVisible = ref(false)
const historyLoading = ref(false)
const historyList = ref([])
// 查询历史分页加载，避免固定只展示 20 条
const historyPage = reactive({ current: 1, size: 20, total: 0, loading: false })
const historyHasMore = computed(() => historyList.value.length < historyPage.total)

const fetchHistory = async (append = false) => {
  if (historyPage.loading) return
  if (!append) historyPage.current = 1
  historyPage.loading = true
  historyLoading.value = true
  try {
    const res = await listQueries({ current: historyPage.current, size: historyPage.size })
    const records = res?.records || []
    historyList.value = append ? historyList.value.concat(records) : records
    historyPage.total = res?.total || 0
  } catch (e) {
    if (!append) historyList.value = []
  } finally {
    historyPage.loading = false
    historyLoading.value = false
  }
}

const loadMoreHistory = () => {
  if (!historyHasMore.value || historyPage.loading) return
  historyPage.current += 1
  fetchHistory(true)
}

const openHistory = () => {
  historyVisible.value = true
  fetchHistory()
}

const formatHistoryTime = (t) => (t ? String(t).replace('T', ' ').slice(0, 19) : '-')

// 回看：载入历史 SQL 与数据源，不自动发起新查询
const handleReviewHistory = (record) => {
  if (record.dataSourceId) sourceId.value = record.dataSourceId
  if (record.naturalLanguage) {
    sqlInputVisible.value = false
    question.value = record.naturalLanguage
  } else {
    sqlInputVisible.value = true
    manualSql.value = record.sqlContent || ''
  }
  result.value = {
    sql: record.sqlContent || '',
    columns: [],
    rows: [],
    rowCount: 0,
    chartType: record.chartType || 'table',
    queryId: record.id
  }
  chartType.value = 'table'
  historyVisible.value = false
  ElMessage.info('已载入历史查询，可点击「重跑」获取最新结果')
}

// 重跑：使用历史记录中的 SQL 直接执行
const handleRerunHistory = async (record) => {
  if (!record.dataSourceId || !record.sqlContent) {
    ElMessage.warning('该历史记录缺少数据源或 SQL')
    return
  }
  historyVisible.value = false
  loading.value = true
  try {
    const res = await executeSql({
      dataSourceId: record.dataSourceId,
      sql: record.sqlContent
    })
    sourceId.value = record.dataSourceId
    if (record.naturalLanguage) {
      question.value = record.naturalLanguage
    }
    result.value = {
      sql: record.sqlContent,
      columns: res.columns,
      rows: res.rows,
      rowCount: res.rowCount,
      durationMs: res.durationMs,
      chartType: record.chartType || 'table',
      queryId: record.id
    }
    chartType.value = 'table'
    await nextTick()
    renderChart()
    ElMessage.success(`重跑完成，返回 ${res.rowCount || 0} 条数据`)
    fetchHistory()
  } catch (e) {
  } finally {
    loading.value = false
  }
}

/* ========== 直接执行 SQL ========== */
const sqlInputVisible = ref(false)
const manualSql = ref('')
const executingSql = ref(false)

const handleExecuteSql = async () => {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!sourceId.value) {
    ElMessage.warning('请先选择数据源')
    return
  }
  if (!manualSql.value.trim()) {
    ElMessage.warning('请输入 SQL')
    return
  }
  executingSql.value = true
  try {
    const res = await executeSql({
      dataSourceId: sourceId.value,
      sql: manualSql.value
    })
    result.value = {
      sql: manualSql.value,
      columns: res.columns,
      rows: res.rows,
      rowCount: res.rowCount,
      durationMs: res.durationMs,
      chartType: 'table',
      // 后端执行手写 SQL 后会返回查询记录 ID，可直接保存为报表
      queryId: res.queryId
    }
    chartType.value = 'table'
    await nextTick()
    renderChart()
    ElMessage.success(`执行完成，返回 ${res.rowCount || 0} 条数据`)
    sqlInputVisible.value = false
    fetchHistory()
  } catch (e) {
  } finally {
    executingSql.value = false
  }
}

// 读取市场/案例预填内容，填入自然语言查询框
const applyPrefill = () => {
  const params = getPrefillParams(route)
  const text = params.question || params.text || params.prompt || params.hotTopic
  if (text) {
    question.value = String(text)
    return
  }
  // 模板提供数据源/周期/指标时，组合成可直接查询的问题
  if (params.metric || params.dataSource) {
    const scope = [params.dataSource, params.period].filter(Boolean).join(' ')
    question.value = `查询${scope ? scope + ' ' : ''}的${params.metric || '数据'}`
  }
}

onMounted(() => {
  applyPrefill()
  fetchSources()
  fetchPoints()
  fetchFeatureCost()
  fetchHistory()
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  disposeChart()
  window.removeEventListener('resize', handleResize)
})
</script>

<template>
  <div class="dq-page">
    <div class="page-inner">
      <div class="page-header">
        <div>
          <h1 class="page-title">自然语言查询</h1>
          <p class="page-subtitle">用自然语言提问，AI 自动生成 SQL 并执行，支持可视化图表</p>
        </div>
        <div class="header-tools">
          <el-button plain @click="openHistory">
            <el-icon><Clock /></el-icon>
            <span>查询历史</span>
          </el-button>
          <el-button plain @click="sqlInputVisible = !sqlInputVisible">
            {{ sqlInputVisible ? '返回自然语言' : '直接执行 SQL' }}
          </el-button>
        </div>
      </div>

      <!-- 查询输入区 -->
      <div class="query-card">
        <PointsEstimate
          :balance="points ?? 0"
          :cost="featureCost"
          :enabled="featureEnabled"
          feature-label="数据查询"
        />

        <!-- 自然语言模式 -->
        <div v-if="!sqlInputVisible" class="nl-input">
          <el-select v-model="sourceId" placeholder="选择数据源" style="width: 220px" filterable>
            <el-option
              v-for="s in sources"
              :key="s.id"
              :label="`${s.name} (${s.dbType})`"
              :value="s.id"
            />
          </el-select>
          <el-input
            v-model="question"
            placeholder="例如：统计每个用户的订单数量，按数量降序排列"
            clearable
            @keyup.enter="handleQuery"
          />
          <div class="btn-wrap">
            <el-button
              type="primary"
              :loading="loading"
              :disabled="!featureEnabled"
              @click="handleQuery"
              >查询</el-button
            >
          </div>
        </div>

        <!-- SQL 模式 -->
        <div v-else class="sql-input">
          <el-select v-model="sourceId" placeholder="选择数据源" style="width: 220px" filterable>
            <el-option
              v-for="s in sources"
              :key="s.id"
              :label="`${s.name} (${s.dbType})`"
              :value="s.id"
            />
          </el-select>
          <el-input
            v-model="manualSql"
            type="textarea"
            :rows="4"
            placeholder="输入 SELECT 查询语句"
          />
          <div class="btn-wrap">
            <el-button
              type="primary"
              :loading="executingSql"
              :disabled="!featureEnabled"
              @click="handleExecuteSql"
              >执行</el-button
            >
          </div>
        </div>
      </div>

      <!-- SQL 展示区 -->
      <div v-if="result" class="sql-card">
        <div class="sql-header">
          <span class="sql-label">生成 SQL</span>
          <div class="sql-actions">
            <span v-if="result.durationMs" class="duration-tag">{{ result.durationMs }}ms</span>
            <el-button size="small" plain @click="copySql">
              {{ sqlCopied ? '已复制' : '复制' }}
            </el-button>
            <el-button
              v-if="result.queryId"
              size="small"
              type="success"
              plain
              @click="handleSaveReport"
            >
              保存为报表
            </el-button>
          </div>
        </div>
        <pre class="sql-code"><code>{{ result.sql }}</code></pre>
      </div>

      <!-- 结果展示区 -->
      <div v-if="result" class="result-card">
        <div class="result-header">
          <span class="result-title">查询结果（{{ result.rowCount || 0 }} 条）</span>
          <div class="result-tools">
            <el-radio-group v-model="chartType" size="small">
              <el-radio-button label="table">表格</el-radio-button>
              <el-radio-button label="bar">柱状图</el-radio-button>
              <el-radio-button label="line">折线图</el-radio-button>
              <el-radio-button label="pie">饼图</el-radio-button>
            </el-radio-group>
            <el-button size="small" plain @click="exportCsv">导出 CSV</el-button>
          </div>
        </div>

        <div v-loading="loading" class="result-body">
          <template v-if="chartType === 'table'">
            <el-table
              v-if="result.rows && result.rows.length > 0"
              :data="result.rows"
              border
              stripe
              style="width: 100%"
              max-height="520"
            >
              <el-table-column
                v-for="col in result.columns"
                :key="col"
                :prop="col"
                :label="col"
                show-overflow-tooltip
                min-width="120"
              />
            </el-table>
            <el-empty v-else description="查询结果为空" />
          </template>
          <div v-else ref="chartRef" class="chart-container"></div>
        </div>
      </div>
    </div>

    <!-- 查询历史抽屉 -->
    <el-drawer v-model="historyVisible" title="查询历史" size="min(520px, 94vw)">
      <div v-loading="historyLoading" class="history-body">
        <el-empty v-if="!historyList.length && !historyLoading" description="暂无查询历史" />
        <div v-for="h in historyList" :key="h.id" class="history-item">
          <div class="history-head">
            <span class="history-name">{{ h.name || h.naturalLanguage || '未命名查询' }}</span>
            <el-tag v-if="h.isSavedReport === 1" size="small" type="success" effect="plain"
              >报表</el-tag
            >
          </div>
          <div class="history-sub">
            <span>#{{ h.id }}</span>
            <span class="dot">·</span>
            <span>{{ formatHistoryTime(h.lastRunTime || h.updateTime || h.createTime) }}</span>
          </div>
          <pre class="history-sql">{{ h.sqlContent || '-' }}</pre>
          <div class="history-actions">
            <el-button size="small" plain @click="handleReviewHistory(h)">回看</el-button>
            <el-button size="small" type="primary" plain @click="handleRerunHistory(h)"
              >重跑</el-button
            >
          </div>
        </div>
        <div v-if="historyHasMore" class="history-more">
          <el-button size="small" text :loading="historyLoading" @click="loadMoreHistory">
            加载更多（剩余 {{ historyPage.total - historyList.length }} 条）
          </el-button>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.dq-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
  background: var(--ds-bg-page);
}

.page-inner {
  max-width: 1200px;
  margin: 0 auto;
}

.page-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  margin-bottom: 24px;
  animation: fadeInUp 0.5s ease both;
}

.page-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 6px;
}

.page-subtitle {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
}

.header-tools {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

/* ---------- 查询历史抽屉 ---------- */
.history-body {
  min-height: 200px;
}

.history-item {
  padding: 12px 14px;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  margin-bottom: 10px;
  background: var(--ds-bg-elevated);
}

.history-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.history-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.history-sub {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin: 4px 0 8px;
}

.history-sql {
  margin: 0 0 10px;
  padding: 8px 10px;
  background: var(--ds-bg-page);
  border-radius: 8px;
  font-family: var(--ds-font-mono);
  font-size: 12px;
  color: var(--ds-text-secondary);
  max-height: 96px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}

.history-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.history-more {
  text-align: center;
  padding: 8px 0 4px;
}

/* 查询输入 */
.query-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 14px;
  padding: 20px;
  box-shadow: var(--ds-shadow);
  margin-bottom: 20px;
  animation: fadeInUp 0.5s ease 0.08s both;
}

.nl-input {
  display: flex;
  gap: 12px;
  align-items: center;
}

.nl-input .el-input {
  flex: 1;
}

.sql-input {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

/* SQL 展示 */
.sql-card {
  background: #1e1e2e;
  border-radius: 14px;
  margin-bottom: 20px;
  overflow: hidden;
  animation: fadeInUp 0.5s ease 0.12s both;
}

.sql-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 20px;
  background: rgba(255, 255, 255, 0.04);
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.sql-label {
  font-size: 13px;
  font-weight: 600;
  color: #a4b5fe;
  font-family: var(--ds-font-mono);
  letter-spacing: 0.04em;
}

.sql-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.duration-tag {
  font-size: 12px;
  color: #7ef0e6;
  font-family: var(--ds-font-mono);
  padding: 2px 8px;
  background: rgba(126, 240, 230, 0.1);
  border-radius: 6px;
}

.sql-code {
  margin: 0;
  padding: 20px;
  font-family: var(--ds-font-mono);
  font-size: 13px;
  line-height: 1.6;
  color: #e0e0f0;
  overflow-x: auto;
  white-space: pre-wrap;
  word-break: break-all;
}

.sql-code code {
  font-family: inherit;
}

/* 结果展示 */
.result-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 14px;
  box-shadow: var(--ds-shadow);
  overflow: hidden;
  animation: fadeInUp 0.5s ease 0.16s both;
}

.result-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid var(--ds-border);
}

.result-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
}

.result-tools {
  display: flex;
  align-items: center;
  gap: 12px;
}

.result-body {
  padding: 20px;
  min-height: 320px;
}

.chart-container {
  width: 100%;
  height: 460px;
}

@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(16px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (max-width: 768px) {
  .nl-input {
    flex-direction: column;
    align-items: stretch;
  }

  .result-header {
    flex-direction: column;
    align-items: flex-start;
    gap: 12px;
  }
}
</style>
