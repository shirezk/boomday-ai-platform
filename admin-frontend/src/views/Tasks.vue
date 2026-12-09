<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown } from '@element-plus/icons-vue'
import {
  pageTasks,
  getTaskById,
  refreshVideoStatus,
  cancelTask,
  rerunTask,
  getTaskStats,
  exportTasks
} from '../api/task'
import { pageUsers } from '../api/user'
import { convertTaskToCase } from '../api/case'
import PaginationBar from '../components/PaginationBar.vue'

const platformOptions = [
  '小红书',
  '抖音',
  'B站',
  '公众号',
  '微博',
  '知乎',
  'AI图片生成',
  'AI视频生成',
  'AI视频Agent',
  'xiaohongshu',
  'douyin',
  'weibo',
  'wechat',
  '电商详情页'
]

const TASK_TYPE_LABELS = {
  video_agent_script: '分镜脚本',
  video_agent_image: '脚本图片',
  video_agent_video: '分镜视频',
  content_generate: '内容生成',
  wechat_article_brief: '公众号选题',
  wechat_article_write: '公众号写作',
  wechat_article_review: '公众号质检',
  ecommerce_product_set: '商品套图',
  ecommerce_aplus_detail: 'A+详情',
  ecommerce_wearing: '服饰穿搭',
  ecommerce_hit_replica: '爆款复刻',
  ecommerce_detail_page: '电商详情页',
  ecommerce_change_bg: '商品换背景',
  ecommerce_white_bg: '商品白底图',
  ecommerce_multi_view: '商品多视角图',
  // 子任务类型
  ecommerce_image_main: '主图',
  ecommerce_image_white_bg: '白底图',
  ecommerce_image_scene: '场景图',
  ecommerce_image_detail: '细节图',
  ecommerce_image_selling_point: '卖点图',
  ecommerce_aplus_module: 'A+模块',
  ecommerce_wearing_image: '穿搭图',
  ecommerce_replica_image: '复刻图',
  ecommerce_detail_module: '详情页模块',
  ecommerce_change_bg_image: '换背景图',
  ecommerce_white_bg_image: '白底图',
  ecommerce_multi_view_image: '多视角图'
}

function taskTypeText(taskType) {
  return TASK_TYPE_LABELS[taskType] || taskType || '-'
}
const statusOptions = [
  { value: 'SUCCESS', label: '成功' },
  { value: 'FAILED', label: '失败' },
  { value: 'RUNNING', label: '运行中' },
  { value: 'PENDING', label: '等待中' },
  { value: 'CANCELLED', label: '已取消' }
]
const dateRangeOptions = [
  { value: '7', label: '近7天' },
  { value: '30', label: '近30天' },
  { value: 'custom', label: '自定义' }
]

const loading = ref(false)
const list = ref([])
const total = ref(0)
const userOptions = ref([])
const query = reactive({
  current: 1,
  size: 10,
  platform: '',
  status: '',
  dateRangeType: '',
  dateRange: [],
  userId: '',
  brand: '',
  llmModel: '',
  module: '',
  taskType: ''
})

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

const stats = ref({
  todayCount: 0,
  successRate: 0,
  failCount: 0
})
const exporting = ref(false)

async function loadStats() {
  try {
    const res = await getTaskStats()
    if (res.data) stats.value = { ...stats.value, ...res.data }
  } catch (e) {
    // ignore
  }
}

function statusType(status) {
  switch (status) {
    case 'SUCCESS':
      return 'success'
    case 'FAILED':
      return 'danger'
    case 'RUNNING':
      return 'primary'
    case 'PENDING':
    default:
      return 'info'
  }
}

function statusText(status) {
  const item = statusOptions.find((s) => s.value === status)
  return item ? item.label : status || '-'
}

function formatTime(val) {
  if (!val) return '-'
  if (Array.isArray(val)) {
    const [y, m, d, h = 0, mi = 0, s = 0] = val
    const pad = (n) => String(n).padStart(2, '0')
    return `${y}-${pad(m)}-${pad(d)} ${pad(h)}:${pad(mi)}:${pad(s)}`
  }
  return String(val).replace('T', ' ')
}

function formatDuration(ms) {
  if (ms == null) return '-'
  if (ms < 1000) return ms + ' ms'
  return (ms / 1000).toFixed(2) + ' s'
}

function formatDate(date) {
  const pad = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

const dateParams = computed(() => {
  const type = query.dateRangeType
  if (type === '7') {
    const end = new Date()
    const start = new Date()
    start.setDate(start.getDate() - 6)
    return { startDate: formatDate(start), endDate: formatDate(end) }
  }
  if (type === '30') {
    const end = new Date()
    const start = new Date()
    start.setDate(start.getDate() - 29)
    return { startDate: formatDate(start), endDate: formatDate(end) }
  }
  if (type === 'custom' && Array.isArray(query.dateRange) && query.dateRange.length === 2) {
    return { startDate: query.dateRange[0], endDate: query.dateRange[1] }
  }
  return { startDate: '', endDate: '' }
})

async function loadUsers() {
  try {
    const res = await pageUsers({ current: 1, size: 1000 })
    const page = res.data || {}
    userOptions.value = page.records || []
  } catch (e) {
    userOptions.value = []
  }
}

async function loadData() {
  loading.value = true
  try {
    const params = { current: query.current, size: query.size }
    if (query.platform) params.platform = query.platform
    if (query.status) params.status = query.status
    if (dateParams.value.startDate) params.startDate = dateParams.value.startDate
    if (dateParams.value.endDate) params.endDate = dateParams.value.endDate
    if (query.userId) params.userId = query.userId
    if (query.brand) params.brand = query.brand
    if (query.llmModel) params.llmModel = query.llmModel
    if (query.module) params.module = query.module
    if (query.taskType) params.taskType = query.taskType
    const res = await pageTasks(params)
    const page = res.data || {}
    list.value = page.records || []
    total.value = page.total || 0
  } finally {
    loading.value = false
  }
}

async function onExport() {
  exporting.value = true
  try {
    const params = {}
    if (query.platform) params.platform = query.platform
    if (query.status) params.status = query.status
    if (dateParams.value.startDate) params.startDate = dateParams.value.startDate
    if (dateParams.value.endDate) params.endDate = dateParams.value.endDate
    if (query.userId) params.userId = query.userId
    if (query.brand) params.brand = query.brand
    if (query.llmModel) params.llmModel = query.llmModel
    if (query.module) params.module = query.module
    if (query.taskType) params.taskType = query.taskType
    const data = await exportTasks(params)
    const blob = new Blob([data], { type: 'text/csv;charset=utf-8' })
    const url = window.URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = 'tasks.csv'
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    window.URL.revokeObjectURL(url)
    ElMessage.success('导出已开始')
  } catch (e) {
    // ignore
  } finally {
    exporting.value = false
  }
}

function onSearch() {
  query.current = 1
  loadData()
}

function onDateRangeTypeChange() {
  if (query.dateRangeType !== 'custom') {
    query.dateRange = []
  }
  onSearch()
}

function onReset() {
  query.platform = ''
  query.status = ''
  query.dateRangeType = ''
  query.dateRange = []
  query.userId = ''
  query.brand = ''
  query.llmModel = ''
  query.module = ''
  query.taskType = ''
  query.current = 1
  loadData()
}

function onPageChange(page) {
  query.current = page
  loadData()
}

function onSizeChange(size) {
  query.size = size
  query.current = 1
  loadData()
}

async function openDetail(row) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    const res = await getTaskById(row.id)
    detail.value = res.data
  } finally {
    detailLoading.value = false
  }
}

async function jumpToTask(taskId) {
  if (!taskId) return
  detailLoading.value = true
  try {
    const res = await getTaskById(taskId)
    detail.value = res.data
  } finally {
    detailLoading.value = false
  }
}

async function onConvertToCase(row) {
  try {
    await convertTaskToCase(row.id)
    ElMessage.success('已转为案例')
  } catch (e) {
    // ignore
  }
}

const refreshingId = ref(null)

async function onRefreshVideoStatus(row) {
  refreshingId.value = row.id
  try {
    const res = await refreshVideoStatus(row.id)
    const updated = res.data
    if (updated) {
      const idx = list.value.findIndex((t) => t.id === row.id)
      if (idx !== -1) {
        list.value[idx] = { ...list.value[idx], ...updated }
      }
      if (updated.status === 'SUCCESS') {
        ElMessage.success('视频已生成完成，状态已更新')
      } else if (updated.status === 'FAILED') {
        ElMessage.warning('视频生成失败：' + (updated.errorMsg || '未知原因'))
      } else {
        ElMessage.info('视频仍在生成中，请稍后再试')
      }
    }
  } catch (e) {
    // ignore
  } finally {
    refreshingId.value = null
  }
}

async function onCancelTask(row) {
  try {
    await ElMessageBox.confirm('取消后任务将不再执行，确认取消该任务？', '取消任务', {
      confirmButtonText: '确认取消',
      cancelButtonText: '再想想',
      type: 'warning'
    })
  } catch (e) {
    return
  }
  try {
    await cancelTask(row.id)
    ElMessage.success('已提交取消请求')
    loadData()
    loadStats()
  } catch (e) {
    // ignore
  }
}

async function onRerunTask(row) {
  try {
    await ElMessageBox.confirm('重跑会按原参数重新生成并重新计费，确认继续？', '重跑任务', {
      confirmButtonText: '确认重跑',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch (e) {
    return
  }
  try {
    await rerunTask(row.id)
    ElMessage.success('已重新发起任务')
    loadData()
    loadStats()
  } catch (e) {
    // ignore
  }
}

function isVideoTask(row) {
  return !!row.videoModel
}

function handleMore(cmd, row) {
  switch (cmd) {
    case 'convert':
      onConvertToCase(row)
      break
    case 'cancel':
      onCancelTask(row)
      break
    case 'rerun':
      onRerunTask(row)
      break
  }
}

const resultSummary = computed(() => {
  if (!detail.value?.results?.length) return ''
  const textResult = detail.value.results.find((r) => r.resultType === 'text' && r.content)
  if (!textResult) return ''
  const content = textResult.content
  return content.length > 200 ? content.substring(0, 200) + '...' : content
})

const totalPointsCost = computed(() => {
  if (!detail.value?.pointsLogs?.length) return 0
  return detail.value.pointsLogs.reduce((sum, log) => {
    const amt = log.changeAmount || 0
    return sum + (amt < 0 ? Math.abs(amt) : 0)
  }, 0)
})

const modelPointsBreakdown = computed(() => {
  if (!detail.value?.pointsLogs?.length) return []
  const map = new Map()
  for (const log of detail.value.pointsLogs) {
    const amt = log.changeAmount || 0
    if (amt >= 0) continue
    const model = log.refLlmModel || log.module || '未分类'
    const cur = map.get(model) || { model, points: 0, count: 0 }
    cur.points += Math.abs(amt)
    cur.count += 1
    map.set(model, cur)
  }
  return Array.from(map.values())
})

onMounted(() => {
  loadUsers()
  loadData()
  loadStats()
})
</script>

<template>
  <div class="tasks-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Task Audit</span>
        <h1 class="std-page-title">任务审计</h1>
        <p class="std-page-lede">查看所有 AI 任务执行记录，追踪内容生成过程与资源消耗</p>
      </div>
      <div class="std-page-head-right">
        <el-button :loading="exporting" @click="onExport">导出 CSV</el-button>
      </div>
    </header>

    <div class="std-page-body">
      <div class="std-stats-grid">
        <div class="std-stat-card">
          <span class="std-stat-label">今日任务数</span>
          <span class="std-stat-value">{{ stats.todayCount }}</span>
          <span class="std-stat-caption">Today's Tasks</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">成功率</span>
          <span class="std-stat-value">{{ stats.successRate }}%</span>
          <span class="std-stat-caption">Success Rate</span>
        </div>
        <div class="std-stat-card">
          <span class="std-stat-label">失败数</span>
          <span class="std-stat-value">{{ stats.failCount }}</span>
          <span class="std-stat-caption">Failed Tasks</span>
        </div>
      </div>

      <div class="std-filter-bar">
        <div class="std-filter-bar-fields">
          <el-select
            v-model="query.platform"
            placeholder="按平台筛选"
            clearable
            style="width: 160px"
            @change="onSearch"
          >
            <el-option v-for="p in platformOptions" :key="p" :value="p" :label="p" />
          </el-select>
          <el-select
            v-model="query.status"
            placeholder="按状态筛选"
            clearable
            style="width: 160px"
            @change="onSearch"
          >
            <el-option
              v-for="s in statusOptions"
              :key="s.value"
              :value="s.value"
              :label="s.label"
            />
          </el-select>
          <el-select
            v-model="query.dateRangeType"
            placeholder="时间范围"
            clearable
            style="width: 140px"
            @change="onDateRangeTypeChange"
          >
            <el-option
              v-for="d in dateRangeOptions"
              :key="d.value"
              :value="d.value"
              :label="d.label"
            />
          </el-select>
          <el-date-picker
            v-if="query.dateRangeType === 'custom'"
            v-model="query.dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            style="width: 260px"
            @change="onSearch"
          />
          <el-select
            v-model="query.userId"
            placeholder="用户筛选"
            clearable
            filterable
            style="width: 200px"
            @change="onSearch"
          >
            <el-option
              v-for="u in userOptions"
              :key="u.id"
              :value="u.id"
              :label="u.nickname ? `${u.nickname}(${u.username})` : u.username"
            />
          </el-select>
          <el-input
            v-model="query.brand"
            placeholder="品牌名筛选"
            clearable
            style="width: 180px"
            @keyup.enter="onSearch"
            @clear="onSearch"
          />
          <el-input
            v-model="query.llmModel"
            placeholder="模型筛选"
            clearable
            style="width: 180px"
            @keyup.enter="onSearch"
            @clear="onSearch"
          />
          <el-input
            v-model="query.module"
            placeholder="模块(如 marketing)"
            clearable
            style="width: 180px"
            @keyup.enter="onSearch"
            @clear="onSearch"
          />
          <el-input
            v-model="query.taskType"
            placeholder="任务类型(如 content_generate)"
            clearable
            style="width: 220px"
            @keyup.enter="onSearch"
            @clear="onSearch"
          />
        </div>
        <div class="std-filter-bar-actions">
          <el-button @click="onReset">重置</el-button>
          <el-button type="primary" @click="onSearch">查询</el-button>
        </div>
      </div>

      <div class="std-table-card">
        <div class="std-table-head">
          <div class="std-table-head-left">
            <h3 class="std-table-title">任务列表</h3>
            <span class="std-table-count">共 {{ total }} 条</span>
          </div>
        </div>

        <el-table v-loading="loading" :data="list" stripe style="width: 100%">
          <el-table-column prop="id" label="ID" min-width="120" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.id }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="userId" label="用户ID" min-width="120" align="center">
            <template #default="{ row }">
              <span class="id-text">{{ row.userId }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="platform" label="平台" width="140" />
          <el-table-column label="任务类型" width="120" align="center">
            <template #default="{ row }">
              <span
                v-if="row.taskType && row.taskType !== 'content_generate'"
                class="std-tag primary"
                >{{ taskTypeText(row.taskType) }}</span
              >
              <span v-else class="text-tertiary">-</span>
            </template>
          </el-table-column>
          <el-table-column prop="brand" label="品牌" width="180" show-overflow-tooltip />
          <el-table-column label="状态" width="120" align="center">
            <template #default="{ row }">
              <span :class="['std-tag', statusType(row.status)]">{{ statusText(row.status) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="耗时" width="120">
            <template #default="{ row }">{{ formatDuration(row.durationMs) }}</template>
          </el-table-column>
          <el-table-column label="创建时间" width="180">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="240" fixed="right">
            <template #default="{ row }">
              <el-button size="small" type="primary" link @click="openDetail(row)"
                >查看详情</el-button
              >
              <el-button
                v-if="isVideoTask(row) && row.status === 'RUNNING'"
                size="small"
                type="success"
                link
                :loading="refreshingId === row.id"
                @click="onRefreshVideoStatus(row)"
                >刷新状态</el-button
              >
              <el-dropdown trigger="click" @command="(cmd) => handleMore(cmd, row)">
                <el-button size="small" type="primary" link>
                  更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
                </el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="convert">转案例</el-dropdown-item>
                    <el-dropdown-item
                      v-if="!['PENDING', 'RUNNING'].includes(row.status)"
                      command="rerun"
                      >重跑任务</el-dropdown-item
                    >
                    <el-dropdown-item
                      v-if="['PENDING', 'RUNNING'].includes(row.status)"
                      command="cancel"
                      >取消任务</el-dropdown-item
                    >
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </template>
          </el-table-column>
        </el-table>

        <div class="std-table-foot">
          <PaginationBar
            v-model:current="query.current"
            v-model:size="query.size"
            :total="total"
            :page-sizes="[10, 20, 50]"
            @change="loadData"
          />
        </div>
      </div>
    </div>

    <el-dialog
      v-model="detailVisible"
      title="任务详情"
      width="800px"
      class="std-dialog"
      destroy-on-close
    >
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detail">
          <!-- I. 基本信息 -->
          <div class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">I.</span>
              <h3 class="std-section-title">基本信息</h3>
              <span class="std-section-sub">Basic Information</span>
            </div>
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="任务ID">{{ detail.id }}</el-descriptions-item>
              <el-descriptions-item label="用户ID">{{ detail.userId }}</el-descriptions-item>
              <el-descriptions-item
                v-if="detail.taskType && detail.taskType !== 'content_generate'"
                label="任务类型"
              >
                {{ taskTypeText(detail.taskType) }}
              </el-descriptions-item>
              <el-descriptions-item label="状态">
                <span :class="['std-tag', statusType(detail.status)]">{{
                  statusText(detail.status)
                }}</span>
              </el-descriptions-item>
              <el-descriptions-item v-if="detail.parentTaskId" label="上级任务">
                <el-link type="primary" @click="jumpToTask(detail.parentTaskId)"
                  >#{{ detail.parentTaskId }} (点击查看)</el-link
                >
              </el-descriptions-item>
              <el-descriptions-item label="耗时">{{
                formatDuration(detail.durationMs)
              }}</el-descriptions-item>
              <el-descriptions-item label="创建时间">{{
                formatTime(detail.createTime)
              }}</el-descriptions-item>
              <el-descriptions-item label="完成时间">{{
                formatTime(detail.finishTime)
              }}</el-descriptions-item>
              <el-descriptions-item v-if="detail.thirdPartyTaskId" label="第三方任务ID" :span="2">
                <span class="id-text">{{ detail.thirdPartyTaskId }}</span>
              </el-descriptions-item>
              <el-descriptions-item v-if="detail.errorMsg" label="错误信息" :span="2">
                <span class="error-msg">{{ detail.errorMsg }}</span>
              </el-descriptions-item>
            </el-descriptions>
          </div>

          <!-- 关联子任务 -->
          <div v-if="detail.subTasks && detail.subTasks.length" class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">·</span>
              <h3 class="std-section-title">关联子任务</h3>
              <span class="std-section-sub">Sub Tasks · {{ detail.subTasks.length }} 项</span>
            </div>
            <el-table :data="detail.subTasks" border size="small" style="width: 100%">
              <el-table-column label="ID" width="100" align="center">
                <template #default="{ row }">
                  <el-link type="primary" @click="jumpToTask(row.id)">{{ row.id }}</el-link>
                </template>
              </el-table-column>
              <el-table-column label="类型" width="120">
                <template #default="{ row }">{{ taskTypeText(row.taskType) }}</template>
              </el-table-column>
              <el-table-column label="状态" width="100" align="center">
                <template #default="{ row }">
                  <span :class="['std-tag', statusType(row.status)]">{{
                    statusText(row.status)
                  }}</span>
                </template>
              </el-table-column>
              <el-table-column label="描述" prop="userPrompt" show-overflow-tooltip />
              <el-table-column label="创建时间" width="160">
                <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
              </el-table-column>
            </el-table>
          </div>

          <!-- II. 用户输入参数 -->
          <div class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">II.</span>
              <h3 class="std-section-title">用户输入参数</h3>
              <span class="std-section-sub">Input Parameters</span>
            </div>
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="品牌">{{ detail.brand || '-' }}</el-descriptions-item>
              <el-descriptions-item label="平台">{{ detail.platform || '-' }}</el-descriptions-item>
              <el-descriptions-item label="大模型">{{
                detail.llmModel || '-'
              }}</el-descriptions-item>
              <el-descriptions-item label="热点话题">{{
                detail.hotTopic || '-'
              }}</el-descriptions-item>
              <el-descriptions-item label="视频模型">{{
                detail.videoModel || '-'
              }}</el-descriptions-item>
              <el-descriptions-item label="生成配图">{{
                detail.withImage === 1 ? '是' : '否'
              }}</el-descriptions-item>
              <el-descriptions-item v-if="detail.userPrompt" label="用户提示词" :span="2">
                <span class="prompt-text">{{ detail.userPrompt }}</span>
              </el-descriptions-item>
              <el-descriptions-item v-if="detail.imagePrompt" label="图片提示词" :span="2">
                <span class="prompt-text">{{ detail.imagePrompt }}</span>
              </el-descriptions-item>
            </el-descriptions>
          </div>

          <!-- III. 生成结果摘要 -->
          <div v-if="resultSummary" class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">III.</span>
              <h3 class="std-section-title">生成结果摘要</h3>
              <span class="std-section-sub">Result Summary · 前200字</span>
            </div>
            <div class="result-summary">{{ resultSummary }}</div>
          </div>

          <!-- IV. 完整 Prompt -->
          <div v-if="detail.fullPrompt" class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">IV.</span>
              <h3 class="std-section-title">完整 Prompt</h3>
              <span class="std-section-sub">Full Prompt</span>
            </div>
            <el-collapse>
              <el-collapse-item title="点击展开查看完整 Prompt" name="prompt">
                <pre class="full-prompt">{{ detail.fullPrompt }}</pre>
              </el-collapse-item>
            </el-collapse>
          </div>

          <!-- V. Token 消耗 & 积分明细 -->
          <div class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">V.</span>
              <h3 class="std-section-title">Token 消耗 & 积分明细</h3>
              <span class="std-section-sub">Token & Points</span>
            </div>
            <el-descriptions :column="3" border size="small">
              <el-descriptions-item label="输入Token">
                {{ detail.promptTokens != null ? detail.promptTokens : '暂无' }}
              </el-descriptions-item>
              <el-descriptions-item label="输出Token">
                {{ detail.completionTokens != null ? detail.completionTokens : '暂无' }}
              </el-descriptions-item>
              <el-descriptions-item label="总Token">
                {{ detail.totalTokens != null ? detail.totalTokens : '暂无' }}
              </el-descriptions-item>
            </el-descriptions>

            <div class="points-overview">
              <div class="points-overview-item">
                <span class="overview-label">总消耗积分</span>
                <span class="overview-value points-deduct">{{ totalPointsCost }}</span>
              </div>
              <div class="points-overview-item">
                <span class="overview-label">消耗流水数</span>
                <span class="overview-value">{{
                  detail.pointsLogs ? detail.pointsLogs.length : 0
                }}</span>
              </div>
            </div>

            <div v-if="modelPointsBreakdown.length" class="model-breakdown">
              <div class="breakdown-title">各模型积分明细</div>
              <el-table :data="modelPointsBreakdown" border size="small" style="width: 100%">
                <el-table-column
                  label="模型/模块"
                  prop="model"
                  min-width="160"
                  show-overflow-tooltip
                />
                <el-table-column label="消耗次数" prop="count" width="100" align="center" />
                <el-table-column label="消耗积分" width="120" align="center">
                  <template #default="{ row }">
                    <span class="points-deduct">{{ row.points }}</span>
                  </template>
                </el-table-column>
              </el-table>
            </div>

            <div v-if="detail.pointsLogs && detail.pointsLogs.length" class="points-logs">
              <div class="breakdown-title">积分流水明细</div>
              <el-table :data="detail.pointsLogs" border size="small" style="width: 100%">
                <el-table-column label="类型" width="80">
                  <template #default="{ row }">
                    <span :class="['std-tag', row.type === 'consume' ? 'danger' : 'success']">
                      {{ row.type === 'consume' ? '消耗' : '充值' }}
                    </span>
                  </template>
                </el-table-column>
                <el-table-column label="积分" width="80">
                  <template #default="{ row }">
                    <span :class="row.changeAmount < 0 ? 'points-deduct' : 'points-add'">
                      {{ row.changeAmount > 0 ? '+' : '' }}{{ row.changeAmount }}
                    </span>
                  </template>
                </el-table-column>
                <el-table-column
                  label="模型"
                  prop="refLlmModel"
                  width="120"
                  show-overflow-tooltip
                />
                <el-table-column label="备注" prop="remark" show-overflow-tooltip />
                <el-table-column label="变动后余额" width="100" prop="balanceAfter" />
                <el-table-column label="时间" width="160">
                  <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
                </el-table-column>
              </el-table>
            </div>
            <el-empty v-else description="无积分流水" :image-size="40" />
          </div>

          <!-- VI. 生成结果列表 -->
          <div v-if="detail.results && detail.results.length" class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">VI.</span>
              <h3 class="std-section-title">生成结果</h3>
              <span class="std-section-sub">Results · {{ detail.results.length }} 项</span>
            </div>
            <div class="result-list">
              <div v-for="(r, idx) in detail.results" :key="idx" class="result-card">
                <div class="result-type">
                  <span class="std-tag">{{ r.resultType }}</span>
                </div>
                <div v-if="r.content" class="result-content">{{ r.content }}</div>
                <div v-if="r.imageUrls && r.imageUrls.length" class="result-images">
                  <el-image
                    v-for="(url, i) in r.imageUrls"
                    :key="i"
                    :src="url"
                    :preview-src-list="r.imageUrls"
                    :initial-index="i"
                    fit="cover"
                    class="result-image"
                    preview-teleported
                  />
                </div>
                <div v-if="r.videoUrl" class="result-video">
                  <video :src="r.videoUrl" controls class="video-tag" />
                  <el-link :href="r.videoUrl" type="primary" target="_blank">视频链接</el-link>
                </div>
                <div v-if="r.audioUrl" class="result-video">
                  <audio :src="r.audioUrl" controls class="video-tag" />
                  <el-link :href="r.audioUrl" type="primary" target="_blank">音频链接</el-link>
                </div>
                <div v-if="r.coverUrl" class="result-cover">
                  <span class="label">封面：</span>
                  <el-image :src="r.coverUrl" fit="cover" class="result-image" preview-teleported />
                </div>
              </div>
            </div>
          </div>
        </template>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.id-text {
  font-family: var(--ds-font-mono);
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.error-msg {
  color: var(--ds-danger);
  word-break: break-all;
  font-style: normal;
}

.detail-body {
  padding: 0;
}

.std-dialog :deep(.el-dialog__body) {
  padding: 24px 28px !important;
}

@media (min-width: 1200px) {
  .detail-body {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 32px;
    align-items: start;
  }
  .std-section {
    margin-bottom: 0;
  }
  .std-section:last-child {
    grid-column: 1 / -1;
  }
}

.prompt-text {
  white-space: pre-wrap;
  word-break: break-all;
  color: var(--ds-text-secondary);
  font-style: normal;
  line-height: 1.7;
}

.result-summary {
  background: var(--ds-bg);
  border: 1px solid var(--ds-border-light);
  padding: 20px 24px;
  font-size: 15px;
  line-height: 1.8;
  color: var(--ds-text-secondary);
  white-space: pre-wrap;
  word-break: break-all;
  font-family: var(--ds-font-body);
  position: relative;
}

.result-summary::before {
  content: '"';
  position: absolute;
  top: 8px;
  left: 12px;
  font-size: 48px;
  font-family: var(--ds-font-display);
  color: var(--ds-primary);
  opacity: 0.2;
  line-height: 1;
}

.full-prompt {
  background: var(--ds-bg);
  border: 1px solid var(--ds-border-light);
  padding: 20px 24px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--ds-text-secondary);
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 400px;
  overflow-y: auto;
  margin: 0;
  font-family: var(--ds-font-mono);
}

.points-logs {
  margin-top: 20px;
}

.points-deduct {
  color: var(--ds-danger);
  font-weight: 600;
  font-family: var(--ds-font-display);
}

.points-add {
  color: var(--ds-success);
  font-weight: 600;
  font-family: var(--ds-font-display);
}

.points-overview {
  display: flex;
  gap: 32px;
  margin-top: 20px;
  padding: 20px 24px;
  background: var(--ds-bg);
  border: 1px solid var(--ds-border-light);
}

.points-overview-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.overview-label {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.1em;
  text-transform: none;
  color: var(--ds-text-tertiary);
  font-family: var(--ds-font-body);
}

.overview-value {
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text);
  font-family: var(--ds-font-display);
  line-height: 1.1;
}

.model-breakdown {
  margin-top: 20px;
}

.breakdown-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin-bottom: 12px;
  font-family: var(--ds-font-display);
  letter-spacing: 0.05em;
}

.result-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.result-card {
  border: 1px solid var(--ds-border-light);
  background: #fff;
  padding: 20px 24px;
  transition: border-color 0.2s ease;
}

.result-card:hover {
  border-color: var(--ds-border);
}

.result-type {
  margin-bottom: 12px;
}

.result-content {
  white-space: pre-wrap;
  word-break: break-all;
  background: var(--ds-bg);
  padding: 16px 20px;
  font-size: 14px;
  line-height: 1.7;
  color: var(--ds-text-secondary);
  border: 1px solid var(--ds-border-light);
}

.result-images {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 16px;
}

.result-image {
  width: 120px;
  height: 120px;
  border: 1px solid var(--ds-border-light);
  object-fit: cover;
}

.result-video {
  margin-top: 16px;
}

.video-tag {
  width: 100%;
  max-height: 320px;
  margin-bottom: 8px;
  border: 1px solid var(--ds-border-light);
}

.result-cover {
  margin-top: 16px;
  display: flex;
  align-items: center;
  gap: 12px;
}

.result-cover .label {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  font-style: normal;
}

.std-dialog :deep(.el-collapse) {
  border: 1px solid var(--ds-border-light);
  border-radius: 0;
}

.std-dialog :deep(.el-collapse-item__header) {
  border-bottom: 1px solid var(--ds-border-light);
  font-family: var(--ds-font-body);
  font-weight: 500;
  background: var(--ds-bg);
  padding-left: 16px;
  padding-right: 16px;
}

.std-dialog :deep(.el-collapse-item__wrap) {
  border-bottom: none;
}

.std-dialog :deep(.el-collapse-item__content) {
  padding: 16px;
}

@media (max-width: 768px) {
  .points-overview {
    flex-direction: column;
    gap: 16px;
  }

  .result-images {
    gap: 8px;
  }

  .result-image {
    width: 80px;
    height: 80px;
  }
}
</style>
