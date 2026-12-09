<script setup>
import { onMounted, onBeforeUnmount, reactive, ref, watch, nextTick } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as echarts from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import {
  TitleComponent,
  TooltipComponent,
  GridComponent,
  LegendComponent
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { listReports, runReport, updateReport, deleteReport } from '../../api/data'
import { downloadBlob, safeFileName } from '../../utils/download'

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

const loading = ref(false)
const reports = ref([])
const currentReport = ref(null)
const result = ref(null)
const running = ref(false)
// 报表执行失败与“空数据”分开标记，避免失败被当成空结果
const runError = ref('')
const listError = ref('')

const chartRef = ref(null)
let chartInstance = null
let refreshTimer = null

// 报表列表分页加载，避免固定只拉取 50 条
const reportPage = reactive({ current: 1, size: 20, total: 0, hasMore: false })

const fetchReports = async (reset = true) => {
  if (reset) reportPage.current = 1
  loading.value = true
  listError.value = ''
  try {
    const res = await listReports({ current: reportPage.current, size: reportPage.size })
    const records = res?.records || []
    reports.value = reset ? records : reports.value.concat(records)
    reportPage.total = res?.total || reports.value.length
    reportPage.hasMore = reports.value.length < reportPage.total
    if (reports.value.length > 0) {
      // 仅在首次加载/重置时自动选中第一条，加载更多不打断当前选择
      if (reset || !currentReport.value) selectReport(reports.value[0])
    } else {
      currentReport.value = null
      result.value = null
    }
  } catch (e) {
    if (reset) {
      reports.value = []
      currentReport.value = null
      result.value = null
    }
    listError.value = e?.message || '报表列表加载失败'
  } finally {
    loading.value = false
  }
}

const loadMoreReports = () => {
  if (!reportPage.hasMore || loading.value) return
  reportPage.current += 1
  fetchReports(false)
}

const selectReport = async (report) => {
  currentReport.value = report
  result.value = null
  runError.value = ''
  await runReportData(report)
  scheduleRefresh(report)
}

const runReportData = async (report) => {
  if (!report) return
  running.value = true
  runError.value = ''
  try {
    const res = await runReport(report.id)
    result.value = res
    await nextTick()
    renderChart(report.chartType)
  } catch (e) {
    result.value = null
    runError.value = e?.message || '报表执行失败，请重试'
  } finally {
    running.value = false
  }
}

/* ========== 导出 ========== */
const buildCsv = (columns, rows) => {
  const header = columns.map((c) => `"${String(c).replace(/"/g, '""')}"`).join(',')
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
  return '\ufeff' + [header, ...lines].join('\n')
}

const reportName = () => currentReport.value?.name || '报表'

const exportCsv = () => {
  if (!result.value?.columns || !result.value?.rows) {
    ElMessage.warning('暂无数据可导出')
    return
  }
  const csv = buildCsv(result.value.columns, result.value.rows)
  downloadBlob(
    new Blob([csv], { type: 'text/csv;charset=utf-8;' }),
    safeFileName(`${reportName()}-${Date.now()}.csv`)
  )
  ElMessage.success('CSV 导出成功')
}

const exportJson = () => {
  if (!result.value) {
    ElMessage.warning('暂无数据可导出')
    return
  }
  const data = {
    name: reportName(),
    sql: currentReport.value?.sqlContent || '',
    chartType: currentReport.value?.chartType || 'table',
    columns: result.value.columns || [],
    rows: result.value.rows || [],
    rowCount: result.value.rowCount || 0,
    exportedAt: new Date().toISOString()
  }
  downloadBlob(
    new Blob([JSON.stringify(data, null, 2)], { type: 'application/json;charset=utf-8' }),
    safeFileName(`${reportName()}-${Date.now()}.json`)
  )
  ElMessage.success('JSON 导出成功')
}

const exportChartImage = () => {
  if (!chartInstance) {
    ElMessage.warning('当前视图没有可导出的图表，请切换为图表类型或导出 JSON')
    return
  }
  const dataUrl = chartInstance.getDataURL({
    type: 'png',
    pixelRatio: 2,
    backgroundColor: '#fff'
  })
  const base64 = dataUrl.split(',')[1]
  const binary = atob(base64)
  const bytes = new Uint8Array(binary.length)
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i)
  downloadBlob(
    new Blob([bytes], { type: 'image/png' }),
    safeFileName(`${reportName()}-${Date.now()}.png`)
  )
  ElMessage.success('图片导出成功')
}

/* ========== 图表渲染 ========== */
const renderChart = (chartType) => {
  if (!result.value || !chartRef.value) return
  if (chartType === 'table' || !chartType) {
    disposeChart()
    return
  }
  if (!chartInstance) {
    chartInstance = echarts.init(chartRef.value)
  }
  const { columns, rows } = result.value
  if (!columns || !rows || rows.length === 0) {
    disposeChart()
    return
  }

  const dimCol = columns[0]
  const valCols = columns.slice(1)
  const dims = rows.map((r) => String(r[dimCol] ?? ''))

  let option = {}
  if (chartType === 'pie') {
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
      type: chartType === 'bar' ? 'bar' : 'line',
      smooth: chartType === 'line',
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

/* ========== 自动刷新 ========== */
const autoRefresh = ref(false)

const scheduleRefresh = (report) => {
  clearRefreshTimer()
  if (!autoRefresh.value || !report || !report.refreshIntervalMinutes) return
  refreshTimer = setInterval(
    () => {
      runReportData(report)
    },
    Math.max(report.refreshIntervalMinutes, 1) * 60 * 1000
  )
}

const clearRefreshTimer = () => {
  if (refreshTimer) {
    clearInterval(refreshTimer)
    refreshTimer = null
  }
}

const toggleAutoRefresh = (val) => {
  autoRefresh.value = val
  scheduleRefresh(currentReport.value)
  ElMessage.success(val ? '已开启自动刷新' : '已关闭自动刷新')
}

/* ========== 编辑报表 ========== */
const editVisible = ref(false)
const editForm = reactive({
  id: null,
  name: '',
  description: '',
  chartType: 'table',
  aiInsight: '',
  refreshIntervalMinutes: null
})

const openEdit = (report) => {
  Object.assign(editForm, {
    id: report.id,
    name: report.name || '',
    description: report.description || '',
    chartType: report.chartType || 'table',
    aiInsight: report.aiInsight || '',
    refreshIntervalMinutes: report.refreshIntervalMinutes
  })
  editVisible.value = true
}

const handleSaveEdit = async () => {
  try {
    await updateReport(editForm.id, {
      name: editForm.name,
      description: editForm.description,
      chartType: editForm.chartType,
      aiInsight: editForm.aiInsight,
      refreshIntervalMinutes: editForm.refreshIntervalMinutes
    })
    ElMessage.success('报表更新成功')
    editVisible.value = false
    fetchReports()
  } catch (e) {}
}

/* ========== 删除报表 ========== */
const handleDelete = (report) => {
  ElMessageBox.confirm(`确定要删除报表「${report.name}」吗？`, '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning'
  })
    .then(async () => {
      await deleteReport(report.id)
      ElMessage.success('删除成功')
      if (currentReport.value && currentReport.value.id === report.id) {
        currentReport.value = null
        result.value = null
      }
      fetchReports()
    })
    .catch(() => {})
}

/* ========== 格式化 ========== */
const formatTime = (t) => {
  if (!t) return '-'
  return String(t).replace('T', ' ').slice(0, 19)
}

const chartTypeLabel = (t) => {
  const map = { table: '表格', bar: '柱状图', line: '折线图', pie: '饼图' }
  return map[t] || '表格'
}

onMounted(() => {
  fetchReports()
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  disposeChart()
  clearRefreshTimer()
  window.removeEventListener('resize', handleResize)
})

watch(currentReport, () => {
  nextTick(() => {
    if (currentReport.value && result.value) {
      renderChart(currentReport.value.chartType)
    }
  })
})
</script>

<template>
  <div class="dr-page">
    <div class="page-inner">
      <div class="page-header">
        <div>
          <h1 class="page-title">智能报表</h1>
          <p class="page-subtitle">查看已保存的报表，支持图表展示与 AI 洞察</p>
        </div>
        <el-button plain @click="fetchReports">刷新列表</el-button>
      </div>

      <div class="report-layout">
        <!-- 左侧：报表卡片列表 -->
        <div v-loading="loading" class="report-list">
          <el-alert
            v-if="listError"
            :title="listError"
            type="error"
            :closable="false"
            show-icon
            class="list-error"
          />
          <div v-if="reports.length === 0 && !loading && !listError" class="list-empty">
            <el-empty description="暂无报表">
              <router-link to="/data/query" class="goto-link">去创建查询 →</router-link>
            </el-empty>
          </div>
          <div
            v-for="r in reports"
            :key="r.id"
            class="report-card"
            :class="{ active: currentReport && currentReport.id === r.id }"
            @click="selectReport(r)"
          >
            <div class="card-top">
              <span class="card-name">{{ r.name }}</span>
              <el-tag size="small" :type="r.chartType === 'table' ? 'info' : ''">
                {{ chartTypeLabel(r.chartType) }}
              </el-tag>
            </div>
            <div class="card-desc">{{ r.description || r.naturalLanguage || '暂无描述' }}</div>
            <div class="card-footer">
              <span class="footer-time">{{ formatTime(r.lastRunTime) }}</span>
              <span class="footer-actions">
                <span class="action-btn" @click.stop="openEdit(r)">编辑</span>
                <span class="action-btn danger" @click.stop="handleDelete(r)">删除</span>
              </span>
            </div>
          </div>
          <div v-if="reportPage.hasMore" class="list-more">
            <el-button size="small" text :loading="loading" @click="loadMoreReports">
              加载更多报表（剩余 {{ reportPage.total - reports.length }} 个）
            </el-button>
          </div>
        </div>

        <!-- 右侧：报表详情 -->
        <div class="report-detail">
          <div v-if="!currentReport" class="detail-empty">
            <el-empty description="请选择左侧报表查看详情" />
          </div>
          <template v-else>
            <!-- 报表头部 -->
            <div class="detail-header">
              <div class="header-left">
                <h2 class="detail-title">{{ currentReport.name }}</h2>
                <div class="detail-meta">
                  <span v-if="currentReport.refreshIntervalMinutes">
                    刷新间隔：{{ currentReport.refreshIntervalMinutes }} 分钟
                  </span>
                  <span>最近执行：{{ formatTime(currentReport.lastRunTime) }}</span>
                </div>
              </div>
              <div class="header-tools">
                <el-switch
                  v-model="autoRefresh"
                  active-text="自动刷新"
                  :disabled="!currentReport.refreshIntervalMinutes"
                  @change="toggleAutoRefresh"
                />
                <el-button size="small" plain :disabled="!result" @click="exportCsv">
                  导出 CSV
                </el-button>
                <el-button size="small" plain :disabled="!result" @click="exportJson">
                  导出 JSON
                </el-button>
                <el-button size="small" plain @click="exportChartImage">导出图片</el-button>
                <el-button
                  size="small"
                  type="primary"
                  :loading="running"
                  @click="runReportData(currentReport)"
                >
                  重新执行
                </el-button>
              </div>
            </div>

            <!-- SQL 展示 -->
            <div v-if="currentReport.sqlContent" class="sql-block">
              <div class="block-label">SQL 语句</div>
              <pre class="sql-code">{{ currentReport.sqlContent }}</pre>
            </div>

            <!-- AI 洞察 -->
            <div v-if="currentReport.aiInsight" class="insight-block">
              <div class="block-label">AI 洞察</div>
              <div class="insight-text">{{ currentReport.aiInsight }}</div>
            </div>

            <!-- 结果展示 -->
            <div v-loading="running" class="result-block">
              <div class="block-label">
                查询结果
                <span v-if="result" class="row-count">{{ result.rowCount || 0 }} 条</span>
              </div>
              <div v-if="runError" class="result-error">
                <el-alert :title="runError" type="error" :closable="false" show-icon />
                <el-button
                  type="primary"
                  plain
                  size="small"
                  class="retry-btn"
                  :loading="running"
                  @click="runReportData(currentReport)"
                >
                  重试
                </el-button>
              </div>
              <div v-else-if="result && result.rows && result.rows.length > 0">
                <div v-if="currentReport.chartType === 'table' || !currentReport.chartType">
                  <el-table :data="result.rows" border stripe max-height="480" style="width: 100%">
                    <el-table-column
                      v-for="col in result.columns"
                      :key="col"
                      :prop="col"
                      :label="col"
                      show-overflow-tooltip
                      min-width="120"
                    />
                  </el-table>
                </div>
                <div v-else ref="chartRef" class="chart-container"></div>
              </div>
              <el-empty v-else description="暂无结果数据" />
            </div>
          </template>
        </div>
      </div>
    </div>

    <!-- 编辑弹窗 -->
    <el-dialog v-model="editVisible" title="编辑报表" width="min(520px, 94vw)">
      <el-form :model="editForm" label-position="top">
        <el-form-item label="报表名称">
          <el-input v-model="editForm.name" placeholder="请输入名称" clearable />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="editForm.description" type="textarea" :rows="2" placeholder="可选" />
        </el-form-item>
        <el-form-item label="图表类型">
          <el-select v-model="editForm.chartType" style="width: 100%">
            <el-option label="表格" value="table" />
            <el-option label="柱状图" value="bar" />
            <el-option label="折线图" value="line" />
            <el-option label="饼图" value="pie" />
          </el-select>
        </el-form-item>
        <el-form-item label="AI 洞察">
          <el-input
            v-model="editForm.aiInsight"
            type="textarea"
            :rows="4"
            placeholder="AI 生成的数据洞察"
          />
        </el-form-item>
        <el-form-item label="刷新间隔（分钟，留空不自动刷新）">
          <el-input-number
            v-model="editForm.refreshIntervalMinutes"
            :min="1"
            :max="1440"
            controls-position="right"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSaveEdit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.dr-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
  background: var(--ds-bg-page);
}

.page-inner {
  max-width: 1280px;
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

.report-layout {
  display: grid;
  grid-template-columns: 340px 1fr;
  gap: 20px;
  align-items: start;
}

/* 报表卡片列表 */
.report-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  animation: fadeInUp 0.5s ease 0.08s both;
}

.list-empty {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 14px;
  padding: 40px 0;
}

.list-error {
  margin-bottom: 0;
}

.list-more {
  text-align: center;
  padding: 4px 0;
}

.result-error {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 12px;
  padding: 8px 0;
}

.goto-link {
  display: inline-block;
  margin-top: 8px;
  color: var(--ds-primary);
  font-size: 13px;
  font-weight: 500;
}

.report-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  padding: 16px 18px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.report-card:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow-hover);
  transform: translateY(-2px);
}

.report-card.active {
  border-color: var(--ds-primary);
  background: linear-gradient(135deg, rgba(77, 107, 254, 0.04), rgba(18, 194, 194, 0.02));
  box-shadow: 0 8px 24px -10px rgba(77, 107, 254, 0.3);
}

.card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.card-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
}

.card-desc {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  line-height: 1.5;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  margin-bottom: 10px;
}

.card-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.footer-time {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.footer-actions {
  display: flex;
  gap: 10px;
}

.action-btn {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-primary);
  cursor: pointer;
}

.action-btn.danger {
  color: #f56c6c;
}

.action-btn:hover {
  opacity: 0.8;
}

/* 报表详情 */
.report-detail {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 14px;
  padding: 24px;
  box-shadow: var(--ds-shadow);
  min-height: 400px;
  animation: fadeInUp 0.5s ease 0.12s both;
}

.detail-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 400px;
}

.detail-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  padding-bottom: 20px;
  border-bottom: 1px solid var(--ds-border);
  margin-bottom: 20px;
}

.detail-title {
  font-size: 20px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 8px;
}

.detail-meta {
  display: flex;
  gap: 16px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.header-tools {
  display: flex;
  align-items: center;
  gap: 16px;
}

/* SQL / 洞察 / 结果区块 */
.sql-block,
.insight-block,
.result-block {
  margin-bottom: 20px;
}

.block-label {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text-secondary);
  margin-bottom: 10px;
  display: flex;
  align-items: center;
  gap: 8px;
}

.row-count {
  font-size: 12px;
  font-weight: 500;
  color: var(--ds-primary);
  background: rgba(77, 107, 254, 0.1);
  padding: 2px 8px;
  border-radius: 6px;
}

.sql-code {
  margin: 0;
  padding: 16px;
  background: #1e1e2e;
  border-radius: 10px;
  font-family: var(--ds-font-mono);
  font-size: 12px;
  line-height: 1.6;
  color: #e0e0f0;
  overflow-x: auto;
  white-space: pre-wrap;
  word-break: break-all;
}

.insight-text {
  padding: 16px;
  background: linear-gradient(135deg, rgba(77, 107, 254, 0.04), rgba(18, 194, 194, 0.03));
  border: 1px solid rgba(77, 107, 254, 0.12);
  border-radius: 10px;
  font-size: 14px;
  line-height: 1.7;
  color: var(--ds-text);
}

.chart-container {
  width: 100%;
  height: 440px;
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

@media (max-width: 900px) {
  .report-layout {
    grid-template-columns: 1fr;
  }

  .detail-header {
    flex-direction: column;
    gap: 12px;
  }
}
</style>
