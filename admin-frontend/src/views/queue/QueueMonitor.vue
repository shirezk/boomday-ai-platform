<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PaginationBar from '../../components/PaginationBar.vue'
import {
  getQueueStats,
  listQueueJobs,
  retryQueueJob,
  getQueueNames,
  listDeadLetters,
  retryDeadLetters,
  discardDeadLetters
} from '../../api/queue'

const loading = ref(false)
const retrying = ref(false)

const stats = ref({
  totalJobs: 0,
  pendingCount: 0,
  runningCount: 0,
  successCount: 0,
  failedCount: 0,
  avgDurationMs: 0,
  failureRate: 0,
  queueBreakdown: []
})

const queueNameOptions = ref([])
const jobList = ref([])

// 死信任务
const deadLetterLoading = ref(false)
const deadLetterBusy = ref(false)
const deadLetterList = ref([])
const deadLetterTotal = ref(0)
const selectedDeadLetters = ref([])
const deadLetterPage = reactive({ page: 1, size: 10 })

const filter = reactive({
  queueName: '',
  status: ''
})

const pagination = reactive({
  page: 1,
  size: 10,
  total: 0
})

const statusOptions = [
  { label: '全部', value: '' },
  { label: '待处理', value: 'pending' },
  { label: '运行中', value: 'running' },
  { label: '成功', value: 'success' },
  { label: '失败', value: 'failed' }
]

const statusTagType = {
  pending: 'info',
  running: 'primary',
  success: 'success',
  failed: 'danger'
}
const statusText = {
  pending: '待处理',
  running: '运行中',
  success: '成功',
  failed: '失败'
}

const statCards = [
  { key: 'totalJobs', label: '总任务数', color: '#6b7280' },
  { key: 'runningCount', label: '运行中', color: '#3b82f6' },
  { key: 'successCount', label: '成功', color: '#22c55e' },
  { key: 'failedCount', label: '失败', color: '#ef4444' }
]

function getStatValue(key) {
  return stats.value[key] || 0
}

function formatDuration(ms) {
  if (ms == null) return '-'
  if (ms < 1000) return `${ms} ms`
  return `${(ms / 1000).toFixed(2)} s`
}

function formatTime(t) {
  if (!t) return '-'
  return t.replace('T', ' ').substring(0, 19)
}

function queueFailureRate(item) {
  if (!item || !item.total) return '0.00%'
  return ((item.failed / item.total) * 100).toFixed(2) + '%'
}

function queuePendingRate(item) {
  if (!item || !item.total) return '0.00%'
  return ((item.pending / item.total) * 100).toFixed(2) + '%'
}

async function fetchStats() {
  try {
    const res = await getQueueStats()
    if (res.data) stats.value = { ...stats.value, ...res.data }
  } catch (e) {
    console.error('获取队列统计失败', e)
  }
}

async function fetchQueueNames() {
  try {
    const res = await getQueueNames()
    if (res.data) {
      queueNameOptions.value = [
        { label: '全部', value: '' },
        ...res.data.map((n) => ({ label: n, value: n }))
      ]
    }
  } catch (e) {
    console.error('获取队列名称失败', e)
  }
}

async function fetchList() {
  loading.value = true
  try {
    const params = {
      page: pagination.page,
      size: pagination.size
    }
    if (filter.queueName) params.queueName = filter.queueName
    if (filter.status) params.status = filter.status
    const res = await listQueueJobs(params)
    if (res.data) {
      jobList.value = res.data.records || []
      pagination.total = res.data.total || 0
    }
  } catch (e) {
    console.error('获取队列任务列表失败', e)
  } finally {
    loading.value = false
  }
}

async function fetchDeadLetters() {
  deadLetterLoading.value = true
  try {
    const res = await listDeadLetters({
      page: deadLetterPage.page,
      size: deadLetterPage.size
    })
    const page = res.data || {}
    deadLetterList.value = page.records || []
    deadLetterTotal.value = page.total || 0
  } catch (e) {
    console.error('获取死信任务失败', e)
  } finally {
    deadLetterLoading.value = false
  }
}

function onDeadLetterSelectionChange(rows) {
  selectedDeadLetters.value = rows
}

function onDeadLetterPageChange(p) {
  deadLetterPage.page = p
  fetchDeadLetters()
}

function onDeadLetterSizeChange(s) {
  deadLetterPage.size = s
  deadLetterPage.page = 1
  fetchDeadLetters()
}

async function handleBatchRetry() {
  if (!selectedDeadLetters.value.length) {
    ElMessage.warning('请先选择需要重试的死信任务')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认批量重试选中的 ${selectedDeadLetters.value.length} 个任务吗？重试会重新校验权限与余额。`,
      '批量重试',
      { type: 'warning' }
    )
  } catch (e) {
    return
  }
  deadLetterBusy.value = true
  try {
    const ids = selectedDeadLetters.value.map((t) => t.id)
    const res = await retryDeadLetters(ids)
    const data = res.data || {}
    ElMessage.success(`重试完成：成功 ${data.success || 0} 个，失败 ${data.failed || 0} 个`)
    fetchDeadLetters()
    fetchList()
    fetchStats()
  } catch (e) {
    // ignore
  } finally {
    deadLetterBusy.value = false
  }
}

async function handleBatchDiscard() {
  if (!selectedDeadLetters.value.length) {
    ElMessage.warning('请先选择需要丢弃的死信任务')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认丢弃选中的 ${selectedDeadLetters.value.length} 个任务吗？任务会被置为已取消。`,
      '批量丢弃',
      { type: 'warning' }
    )
  } catch (e) {
    return
  }
  deadLetterBusy.value = true
  try {
    const ids = selectedDeadLetters.value.map((t) => t.id)
    const res = await discardDeadLetters(ids)
    const data = res.data || {}
    ElMessage.success(`丢弃完成：成功 ${data.success || 0} 个，失败 ${data.failed || 0} 个`)
    fetchDeadLetters()
  } catch (e) {
    // ignore
  } finally {
    deadLetterBusy.value = false
  }
}

function handleQuery() {
  pagination.page = 1
  fetchList()
}

function handleReset() {
  filter.queueName = ''
  filter.status = ''
  pagination.page = 1
  fetchList()
}

function handlePageChange(p) {
  pagination.page = p
  fetchList()
}

function handleSizeChange(s) {
  pagination.size = s
  pagination.page = 1
  fetchList()
}

async function handleRetry(row) {
  try {
    await ElMessageBox.confirm(`确认重试队列任务 #${row.id} ?`, '重试确认', { type: 'warning' })
    retrying.value = true
    await retryQueueJob(row.id)
    ElMessage.success('已提交重试')
    fetchList()
    fetchStats()
  } catch (e) {
    if (e !== 'cancel') console.error(e)
  } finally {
    retrying.value = false
  }
}

onMounted(() => {
  fetchStats()
  fetchQueueNames()
  fetchList()
  fetchDeadLetters()
})
</script>

<template>
  <div class="queue-monitor-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Queue Monitor</span>
        <h1 class="std-page-title">队列监控</h1>
        <p class="std-page-lede">监控队列任务执行状态，支持失败任务重试 — 实时掌握队列健康度</p>
      </div>
      <div class="std-page-head-right">
        <el-button @click="fetchStats">刷新统计</el-button>
        <el-button type="primary" @click="fetchList">刷新列表</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <section class="std-stat-row">
        <div class="std-stat-card">
          <span class="std-stat-label">总任务数</span>
          <span class="std-stat-value">{{ stats.totalJobs }}</span>
          <span class="std-stat-caption">全部队列累计</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">运行中</span>
          <span class="std-stat-value">{{ stats.runningCount }}</span>
          <span class="std-stat-caption">正在执行的任务</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">成功</span>
          <span class="std-stat-value">{{ stats.successCount }}</span>
          <span class="std-stat-caption">已完成成功</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">失败</span>
          <span class="std-stat-value std-stat-accent">{{ stats.failedCount }}</span>
          <span class="std-stat-caption">需重试或排查</span>
        </div>
      </section>

      <section class="std-section">
        <div class="std-section-head">
          <span class="std-section-num">I.</span>
          <h2 class="std-section-title">概览指标</h2>
        </div>
        <div class="std-section-body">
          <div class="overview-row">
            <div class="overview-item">
              <span class="overview-label">平均执行时长</span>
              <span class="overview-value">{{ formatDuration(stats.avgDurationMs) }}</span>
            </div>
            <div class="overview-item">
              <span class="overview-label">失败率</span>
              <span class="overview-value" :class="{ 'is-accent': stats.failureRate > 0 }">
                {{ stats.failureRate.toFixed(2) }}%
              </span>
            </div>
            <div class="overview-item">
              <span class="overview-label">待处理</span>
              <span class="overview-value">{{ stats.pendingCount }}</span>
            </div>
          </div>
        </div>
      </section>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">队列分组统计</h3>
            <span class="std-table-count">共 {{ stats.queueBreakdown.length }} 个队列</span>
          </div>
        </div>
        <el-table :data="stats.queueBreakdown" stripe size="default">
          <el-table-column prop="queueName" label="队列名称" min-width="160" />
          <el-table-column prop="total" label="总任务数" width="110" />
          <el-table-column prop="pending" label="待处理" width="100" />
          <el-table-column prop="running" label="运行中" width="100" />
          <el-table-column prop="success" label="成功" width="100" />
          <el-table-column prop="failed" label="失败" width="100" />
          <el-table-column label="失败率" width="110">
            <template #default="{ row }">
              <span :class="{ 'rate-accent': row.failed > 0 }">{{ queueFailureRate(row) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="平均时长" width="130">
            <template #default="{ row }">
              {{ formatDuration(row.avgDurationMs) }}
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <span class="std-filter-label">筛选</span>
          <el-select
            v-model="filter.queueName"
            placeholder="队列名称"
            clearable
            style="width: 180px"
          >
            <el-option
              v-for="o in queueNameOptions"
              :key="o.value"
              :label="o.label"
              :value="o.value"
            />
          </el-select>
          <el-select v-model="filter.status" placeholder="状态" clearable style="width: 140px">
            <el-option
              v-for="o in statusOptions"
              :key="o.value"
              :label="o.label"
              :value="o.value"
            />
          </el-select>
        </div>
        <div class="std-filter-bar-actions">
          <el-button @click="handleReset">重置</el-button>
          <el-button type="primary" @click="handleQuery">查询</el-button>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">任务列表</h3>
            <span class="std-table-count">共 {{ pagination.total }} 条</span>
          </div>
        </div>
        <el-table v-loading="loading" :data="jobList" stripe size="default">
          <el-table-column prop="id" label="ID" min-width="120" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column
            prop="queueName"
            label="队列名称"
            min-width="140"
            show-overflow-tooltip
          />
          <el-table-column prop="jobId" label="任务ID" min-width="120" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="id-text">{{ row.jobId }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="statusTagType[row.status] || 'info'">
                {{ statusText[row.status] || row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="开始时间" width="170">
            <template #default="{ row }">{{ formatTime(row.startedAt) }}</template>
          </el-table-column>
          <el-table-column label="完成时间" width="170">
            <template #default="{ row }">{{ formatTime(row.finishedAt) }}</template>
          </el-table-column>
          <el-table-column label="耗时(ms)" width="110">
            <template #default="{ row }">{{
              row.durationMs != null ? row.durationMs : '-'
            }}</template>
          </el-table-column>
          <el-table-column prop="error" label="错误信息" min-width="200" show-overflow-tooltip />
          <el-table-column label="操作" width="110" fixed="right">
            <template #default="{ row }">
              <div class="std-actions">
                <el-button
                  v-if="row.status === 'failed'"
                  size="small"
                  type="warning"
                  link
                  :loading="retrying"
                  @click="handleRetry(row)"
                  >重试</el-button
                >
                <span v-else class="muted-text">-</span>
              </div>
            </template>
          </el-table-column>
        </el-table>

        <div class="std-table-foot">
          <PaginationBar
            :total="pagination.total"
            :current="pagination.page"
            :size="pagination.size"
            @update:current="handlePageChange"
            @update:size="handleSizeChange"
            @change="fetchList"
          />
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">死信任务</h3>
            <span class="std-table-count">共 {{ deadLetterTotal }} 条</span>
          </div>
          <div class="std-table-head-right std-actions">
            <el-button
              size="small"
              type="warning"
              :loading="deadLetterBusy"
              :disabled="!selectedDeadLetters.length"
              @click="handleBatchRetry"
              >批量重试</el-button
            >
            <el-button
              size="small"
              type="danger"
              :loading="deadLetterBusy"
              :disabled="!selectedDeadLetters.length"
              @click="handleBatchDiscard"
              >批量丢弃</el-button
            >
          </div>
        </div>
        <el-table
          v-loading="deadLetterLoading"
          :data="deadLetterList"
          stripe
          size="default"
          @selection-change="onDeadLetterSelectionChange"
        >
          <el-table-column type="selection" width="48" />
          <el-table-column prop="id" label="任务ID" width="110" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="userId" label="用户ID" width="100" align="center" />
          <el-table-column prop="module" label="模块" width="120" show-overflow-tooltip />
          <el-table-column prop="taskType" label="任务类型" width="160" show-overflow-tooltip />
          <el-table-column prop="platform" label="平台" width="100" />
          <el-table-column prop="attemptCount" label="重试次数" width="100" align="center" />
          <el-table-column label="最后错误" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">{{ row.lastError || row.errorMsg || '-' }}</template>
          </el-table-column>
          <el-table-column label="更新时间" width="170">
            <template #default="{ row }">{{ formatTime(row.updateTime) }}</template>
          </el-table-column>
        </el-table>
        <div class="std-table-foot">
          <PaginationBar
            :total="deadLetterTotal"
            :current="deadLetterPage.page"
            :size="deadLetterPage.size"
            @update:current="onDeadLetterPageChange"
            @update:size="onDeadLetterSizeChange"
            @change="fetchDeadLetters"
          />
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.queue-monitor-page {
  max-width: 100%;
}

.std-stat-accent {
  color: var(--ds-danger);
}

.overview-row {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 20px;
}

.overview-item {
  display: flex;
  flex-direction: column;
  gap: 8px;
  text-align: center;
  padding: 8px 12px;
  border-right: 1px solid var(--ds-border-light);
}

.overview-item:last-child {
  border-right: none;
}

.overview-label {
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.12em;
  text-transform: none;
  color: var(--ds-text-tertiary);
}

.overview-value {
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text);
  line-height: 1.1;
  letter-spacing: -0.02em;
  font-family: var(--ds-font-display);
  font-variant-numeric: tabular-nums;
}

.overview-value.is-accent {
  color: var(--ds-danger);
}

.rate-accent {
  color: var(--ds-danger);
  font-weight: 600;
}

.muted-text {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  font-style: normal;
}

@media (max-width: 768px) {
  .overview-row {
    grid-template-columns: 1fr;
    gap: 16px;
  }

  .overview-item {
    border-right: none;
    border-bottom: 1px solid var(--ds-border-light);
    padding-bottom: 12px;
  }

  .overview-item:last-child {
    border-bottom: none;
  }

  .overview-value {
    font-size: 24px;
  }
}
</style>
