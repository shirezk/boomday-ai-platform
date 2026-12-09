<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import {
  getUserTasks,
  getUserTaskDetail,
  cancelTask,
  retryTask,
  batchCancelTasks,
  exportTasks
} from '../api/task'
import { useAuthStore } from '../store/auth'
import { toHtml } from '../utils/markdown'
import { track } from '../utils/track'
import { navigateToTaskTool, resolveTaskToolRoute } from '../utils/taskNavigation'
import VideoAgentScriptDetail from '../components/VideoAgentScriptDetail.vue'
import XhsNotePreview from '../components/XhsNotePreview.vue'
import XhsReviewPanel from '../components/XhsReviewPanel.vue'
import SkeletonList from '../components/SkeletonList.vue'
import ResultFeedback from '../components/ResultFeedback.vue'
import { encodePrefill } from '../utils/prefill'
import { parseXhsContent } from '../utils/xhsContent'
import { taskTitle, taskTypeLabel } from '../utils/taskLabels'
import { downloadBlob, downloadUrl } from '../utils/download'
import { formatDateTime } from '../utils/datetime'

const authStore = useAuthStore()
const route = useRoute()
const router = useRouter()

const query = reactive({
  current: 1,
  size: 10,
  platform: '',
  status: ''
})
const tableData = ref([])
const total = ref(0)
const loading = ref(false)
// 列表加载失败时保留错误态，提供重试，避免静默显示为空列表
const loadError = ref(false)
// 批量操作勾选的任务ID（翻页/刷新时清空，避免误取消不可见任务）
const selectedIds = ref([])
// 仅排队中/执行中的任务可批量取消，全选也限定在这些任务上
const selectableRows = computed(() =>
  tableData.value.filter((row) => row.status === 'PENDING' || row.status === 'RUNNING')
)
const allSelected = computed(
  () => selectableRows.value.length > 0 && selectedIds.value.length === selectableRows.value.length
)

// 全平台列表（与后端平台枚举保持一致）
const PLATFORM_LIST = [
  '小红书',
  '抖音',
  'B站',
  '公众号',
  '微博',
  '知乎',
  'AI图片生成',
  'AI视频生成',
  'AI视频Agent'
]

const platformOptions = computed(() => {
  const set = new Set(PLATFORM_LIST)
  for (const o of authStore.platformPermissions || []) {
    set.add(o.platform)
  }
  return Array.from(set)
})

const statusOptions = [
  { value: 'PENDING', label: '待执行' },
  { value: 'RUNNING', label: '执行中' },
  { value: 'SUCCESS', label: '成功' },
  { value: 'FAILED', label: '失败' },
  { value: 'CANCELLED', label: '已取消' }
]

const statusClass = (status) => {
  const m = {
    PENDING: 'pending',
    RUNNING: 'running',
    SUCCESS: 'success',
    FAILED: 'failed',
    CANCELLED: 'cancelled'
  }
  return m[status] || 'pending'
}

const statusLabel = (status) => {
  const s = statusOptions.find((o) => o.value === status)
  return s ? s.label : status || '-'
}

const isVideoAgentTask = (row) =>
  row.module === 'video_agent' ||
  row.module === 'video_studio' ||
  row.platform === 'AI视频Agent' ||
  row.platform === 'AI短视频工作室'

// 仅旧版 AI 视频 Agent 的文本结果为分镜脚本 JSON，需要专用渲染
const isVideoAgentScript = (row) => row.module === 'video_agent' || row.platform === 'AI视频Agent'

const handleJumpToTask = async (taskId) => {
  if (!taskId) return
  detailLoading.value = true
  try {
    detail.value = await getUserTaskDetail(taskId)
  } catch (e) {
  } finally {
    detailLoading.value = false
  }
}

const formatDuration = (ms) => {
  if (ms === null || ms === undefined) return '-'
  if (ms < 1000) return ms + ' ms'
  return (ms / 1000).toFixed(1) + ' s'
}

const fetchList = async () => {
  loading.value = true
  selectedIds.value = []
  loadError.value = false
  try {
    const params = { current: query.current, size: query.size, includeResults: false }
    if (query.platform) params.platform = query.platform
    if (query.status) params.status = query.status
    const res = await getUserTasks(params)
    tableData.value = res.records || []
    total.value = res.total || 0
  } catch (e) {
    tableData.value = []
    total.value = 0
    loadError.value = true
  } finally {
    loading.value = false
  }
}

const handleSearch = () => {
  query.current = 1
  fetchList()
}

const handleReset = () => {
  query.platform = ''
  query.status = ''
  query.current = 1
  fetchList()
}

const handlePageChange = (p) => {
  query.current = p
  fetchList()
}

const handleSizeChange = (s) => {
  query.size = s
  query.current = 1
  fetchList()
}

const cancellingId = ref(null)

const canCancel = (row) => row.status === 'PENDING' || row.status === 'RUNNING'

const handleCancelTask = async (row) => {
  try {
    await ElMessageBox.confirm(
      '取消后任务将不再执行，已消耗的积分不会退回，确认取消？',
      '取消任务',
      { confirmButtonText: '确认取消', cancelButtonText: '再想想', type: 'warning' }
    )
  } catch (e) {
    return
  }
  cancellingId.value = row.id
  try {
    await cancelTask(row.id)
    ElMessage.success('已提交取消请求')
    fetchList()
  } catch (e) {
    // 拦截器已提示
  } finally {
    cancellingId.value = null
  }
}

/* ---------- 多选与批量取消 ---------- */
const batchCancelling = ref(false)

const isSelected = (row) => selectedIds.value.includes(row.id)

const toggleSelect = (row) => {
  if (isSelected(row)) {
    selectedIds.value = selectedIds.value.filter((id) => id !== row.id)
  } else {
    selectedIds.value = [...selectedIds.value, row.id]
  }
}

const toggleSelectAll = () => {
  selectedIds.value = allSelected.value ? [] : selectableRows.value.map((row) => row.id)
}

const handleBatchCancel = async () => {
  if (!selectedIds.value.length) return
  try {
    await ElMessageBox.confirm(
      `确认取消选中的 ${selectedIds.value.length} 个任务？已消耗的积分不会退回。`,
      '批量取消任务',
      { confirmButtonText: '确认取消', cancelButtonText: '再想想', type: 'warning' }
    )
  } catch (e) {
    return
  }
  batchCancelling.value = true
  try {
    const res = await batchCancelTasks(selectedIds.value.slice())
    const successCount = res?.successCount || 0
    const failCount = res?.failCount || 0
    if (failCount > 0) {
      ElMessage.warning(`成功取消 ${successCount} 个，失败 ${failCount} 个`)
    } else {
      ElMessage.success(`已取消 ${successCount} 个任务`)
    }
    fetchList()
  } catch (e) {
    // 拦截器已提示
  } finally {
    batchCancelling.value = false
  }
}

/* ---------- 导出任务历史 ---------- */
const exporting = ref(false)

const todayStamp = () => {
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}`
}

const handleExport = async () => {
  exporting.value = true
  try {
    const params = {}
    if (query.platform) params.platform = query.platform
    if (query.status) params.status = query.status
    const blob = await exportTasks(params)
    downloadBlob(blob, `tasks-${todayStamp()}.csv`)
    ElMessage.success('导出已开始')
  } catch (e) {
    // 拦截器已提示
  } finally {
    exporting.value = false
  }
}

/* ---------- 重跑失败/取消任务 ---------- */
const retryingId = ref(null)
const canRetry = (row) => row.status === 'FAILED' || row.status === 'CANCELLED'

const handleRetryTask = async (row) => {
  try {
    await ElMessageBox.confirm(
      '重跑会重新校验权限与余额，并可能再次扣费，确认重跑该任务？',
      '重跑任务',
      { confirmButtonText: '确认重跑', cancelButtonText: '取消', type: 'warning' }
    )
  } catch (e) {
    return
  }
  retryingId.value = row.id
  try {
    await retryTask(row.id)
    ElMessage.success('已提交重跑，可在列表中查看新任务')
    track('task_retry', { taskId: row.id })
    fetchList()
  } catch (e) {
    // 拦截器已提示
  } finally {
    retryingId.value = null
  }
}

const drawerVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

const xhsReviewVisible = ref(false)
const xhsPreviewVisible = ref(false)
const xhsReviewPayload = reactive({ title: '', body: '', tags: [] })
const xhsPreviewPayload = reactive({ title: '', body: '', tags: [], images: [] })
const xhsActiveResult = ref(null)

const openXhsReview = (resultItem) => {
  const note = parseXhsContent(resultItem?.content || '')
  xhsActiveResult.value = resultItem
  Object.assign(xhsReviewPayload, note)
  xhsReviewVisible.value = true
}

const openXhsPreview = (resultItem) => {
  const note = parseXhsContent(resultItem?.content || '')
  Object.assign(xhsPreviewPayload, note, { images: resultItem?.imageUrls || [] })
  xhsPreviewVisible.value = true
}

const applyXhsRewrite = (payload) => {
  if (!xhsActiveResult.value || !payload) return
  const title = payload.title || xhsReviewPayload.title
  const body = payload.body || xhsReviewPayload.body
  const tags = payload.tags && payload.tags.length ? payload.tags : xhsReviewPayload.tags
  const tagLine = tags.map((t) => `#${String(t).replace(/^#/, '')}`).join(' ')
  xhsActiveResult.value.content = `# ${title}\n\n${body}${tagLine ? `\n\n${tagLine}` : ''}`
  Object.assign(xhsReviewPayload, { title, body, tags })
}

// 复制文本结果，方便用户自行保存
const copyResult = async (resultItem) => {
  try {
    await navigator.clipboard.writeText(resultItem?.content || '')
    ElMessage.success('已复制到剪贴板')
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error('复制失败，请手动选择文本复制')
    }
  }
}

// 下载该结果下的全部图片，逐张触发避免浏览器拦截
const downloadResultImages = async (resultItem) => {
  const urls = resultItem?.imageUrls || []
  if (!urls.length) {
    ElMessage.warning('暂无可下载的图片')
    return
  }
  for (let i = 0; i < urls.length; i++) {
    await downloadUrl(urls[i], `历史图片-${i + 1}.png`)
    // 留出浏览器处理下载的时间
    await new Promise((resolve) => setTimeout(resolve, 200))
  }
}

// 回到任务对应的原工具，并回填品牌/提示词等参数
const canGoTool = (row) => !!resolveTaskToolRoute(row)

const goTool = (row) => {
  if (!navigateToTaskTool(router, row)) {
    ElMessage.warning('该任务暂无对应的工具页')
  }
}

// 历史结果直接送合规审核，免去复制粘贴
const goAuditResult = (resultItem) => {
  const prefill = encodePrefill({
    id: detail.value?.id,
    name: `历史任务 #${detail.value?.id}`,
    source: 'history',
    params: { text: resultItem?.content || '' }
  })
  router.push(`/audit/text?prefill=${prefill}`)
}

// 跳转发布中心，把历史内容继续分发到多平台
const goPublishCenter = () => {
  router.push('/publish')
}

const handleDetail = async (row) => {
  drawerVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getUserTaskDetail(row.id)
  } catch (e) {
  } finally {
    detailLoading.value = false
  }
}

onMounted(async () => {
  if (!authStore.platformPermissions || authStore.platformPermissions.length === 0) {
    try {
      await authStore.fetchPlatformPermissions()
    } catch (e) {}
  }
  fetchList()
  // 从积分明细/通知跳转过来时，直接打开对应任务详情
  const taskId = route.query.taskId ? Number(route.query.taskId) : null
  if (taskId) {
    handleDetail({ id: taskId })
  }
})
</script>

<template>
  <div class="history-page">
    <div class="page-inner">
      <div class="page-header">
        <h1 class="page-title">任务历史</h1>
        <div class="filters">
          <select v-model="query.platform" class="ds-select">
            <option value="">全部平台</option>
            <option v-for="p in platformOptions" :key="p" :value="p">{{ p }}</option>
          </select>
          <select v-model="query.status" class="ds-select">
            <option value="">全部状态</option>
            <option v-for="s in statusOptions" :key="s.value" :value="s.value">
              {{ s.label }}
            </option>
          </select>
          <button class="ds-btn" @click="handleSearch">查询</button>
          <button class="ds-btn ghost" @click="handleReset">重置</button>
        </div>
      </div>

      <!-- 批量操作与导出工具栏 -->
      <div class="batch-toolbar">
        <label class="select-all">
          <input type="checkbox" :checked="allSelected" @change="toggleSelectAll" />
          全选本页
        </label>
        <span class="selected-count">已选 {{ selectedIds.length }} 项</span>
        <div class="toolbar-actions">
          <button class="ds-btn ghost" @click="goPublishCenter">发布中心</button>
          <button
            class="ds-btn ghost"
            :disabled="exporting"
            @click="handleExport"
          >
            {{ exporting ? '导出中…' : '导出 CSV' }}
          </button>
          <button
            class="ds-btn danger"
            :disabled="!selectedIds.length || batchCancelling"
            @click="handleBatchCancel"
          >
            {{ batchCancelling ? '取消中…' : '批量取消' }}
          </button>
        </div>
      </div>

      <div class="task-list">
        <SkeletonList v-if="loading" :count="4" />
        <div v-else-if="loadError" class="empty-state">
          <p>任务列表加载失败</p>
          <button class="ds-btn" @click="fetchList">重新加载</button>
        </div>
        <div v-else-if="tableData.length === 0" class="empty-state">
          <p>暂无任务记录</p>
        </div>
        <div v-for="row in tableData" :key="row.id" class="task-card" @click="handleDetail(row)">
          <div class="task-card-top">
            <div class="task-top-left">
              <input
                type="checkbox"
                class="task-check"
                :checked="isSelected(row)"
                :disabled="!canCancel(row)"
                :title="canCancel(row) ? '' : '仅排队中或执行中的任务可取消'"
                @click.stop
                @change.stop="toggleSelect(row)"
              />
              <span class="task-platform">{{ row.platform || '通用' }}</span>
              <span v-if="taskTypeLabel(row.taskType)" class="task-type-tag">{{
                taskTypeLabel(row.taskType)
              }}</span>
            </div>
            <span class="task-status" :class="statusClass(row.status)">
              <span class="status-dot"></span>
              {{ statusLabel(row.status) }}
            </span>
          </div>
          <div class="task-brand">
            <template v-if="isVideoAgentTask(row)"> </template>
            <template v-else>
              {{ taskTitle(row) }}
            </template>
          </div>
          <div v-if="isVideoAgentTask(row)" class="task-prompt">{{ row.userPrompt }}</div>
          <div
            v-if="row.parentTaskId"
            class="task-parent-link"
            @click.stop="handleJumpToTask(row.parentTaskId)"
          >
            ⬆ 上级任务 #{{ row.parentTaskId }}
          </div>
          <div class="task-card-bottom">
            <span class="task-meta">耗时 {{ formatDuration(row.durationMs) }}</span>
            <span class="task-meta">{{ formatDateTime(row.createTime) }}</span>
            <button
              v-if="canGoTool(row)"
              class="task-tool-btn"
              @click.stop="goTool(row)"
            >
              回到原工具
            </button>
            <button
              v-if="canRetry(row)"
              class="task-retry-btn"
              :disabled="retryingId === row.id"
              @click.stop="handleRetryTask(row)"
            >
              {{ retryingId === row.id ? '重跑中…' : '重跑' }}
            </button>
            <button
              v-if="canCancel(row)"
              class="task-cancel-btn"
              :disabled="cancellingId === row.id"
              @click.stop="handleCancelTask(row)"
            >
              {{ cancellingId === row.id ? '取消中…' : '取消任务' }}
            </button>
          </div>
        </div>
      </div>

      <div v-if="total > 0" class="pagination">
        <el-pagination
          v-model:current-page="query.current"
          v-model:page-size="query.size"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </div>

    <el-drawer v-model="drawerVisible" class="resizable-drawer" size="92%" :with-header="false" resizable>
      <div class="drawer-content">
        <div class="drawer-header">
          <span class="drawer-title">任务详情</span>
          <span class="drawer-close" @click="drawerVisible = false">✕</span>
        </div>
        <div v-loading="detailLoading" class="drawer-body">
          <template v-if="detail">
            <div class="detail-meta">
              <div class="meta-row">
                <span class="meta-label">平台</span>
                <span class="meta-value">{{ detail.platform }}</span>
              </div>
              <div v-if="taskTypeLabel(detail.taskType)" class="meta-row">
                <span class="meta-label">任务类型</span>
                <span class="meta-value">{{ taskTypeLabel(detail.taskType) }}</span>
              </div>
              <div v-if="detail.userPrompt" class="meta-row">
                <span class="meta-label">任务说明</span>
                <span class="meta-value">{{ detail.userPrompt }}</span>
              </div>
              <div v-if="detail.brand" class="meta-row">
                <span class="meta-label">品牌</span>
                <span class="meta-value">{{ detail.brand }}</span>
              </div>
              <div class="meta-row">
                <span class="meta-label">状态</span>
                <span class="meta-value">
                  <span class="task-status" :class="statusClass(detail.status)">
                    <span class="status-dot"></span>
                    {{ statusLabel(detail.status) }}
                  </span>
                </span>
              </div>
              <div v-if="detail.parentTaskId" class="meta-row">
                <span class="meta-label">上级任务</span>
                <span class="meta-value">
                  <a class="task-link" @click="handleJumpToTask(detail.parentTaskId)"
                    >#{{ detail.parentTaskId }} (点击查看)</a
                  >
                </span>
              </div>
              <div class="meta-row">
                <span class="meta-label">耗时</span>
                <span class="meta-value">{{ formatDuration(detail.durationMs) }}</span>
              </div>
              <div class="meta-row">
                <span class="meta-label">创建时间</span>
                <span class="meta-value">{{ formatDateTime(detail.createTime) }}</span>
              </div>
              <div class="meta-row">
                <span class="meta-label">完成时间</span>
                <span class="meta-value">{{ formatDateTime(detail.finishTime, '-') }}</span>
              </div>
              <div v-if="detail.attemptCount != null" class="meta-row">
                <span class="meta-label">尝试次数</span>
                <span class="meta-value">{{ detail.attemptCount }} 次</span>
              </div>
              <div v-if="detail.nextRetryAt" class="meta-row">
                <span class="meta-label">下次重试</span>
                <span class="meta-value">{{ formatDateTime(detail.nextRetryAt) }}</span>
              </div>
              <div v-if="detail.lastError" class="meta-row">
                <span class="meta-label">最近错误</span>
                <span class="meta-value error">{{ detail.lastError }}</span>
              </div>
              <div v-if="detail.refundedPoints != null" class="meta-row">
                <span class="meta-label">已退回积分</span>
                <span class="meta-value">{{ detail.refundedPoints }}</span>
              </div>
              <div v-if="detail.errorMsg" class="meta-row">
                <span class="meta-label">错误信息</span>
                <span class="meta-value error">{{ detail.errorMsg }}</span>
              </div>
              <div v-if="canGoTool(detail)" class="meta-row">
                <span class="meta-label">原工具</span>
                <span class="meta-value">
                  <el-button link type="primary" @click="goTool(detail)">回到原工具 →</el-button>
                </span>
              </div>
            </div>

            <div v-if="detail.subTasks && detail.subTasks.length" class="detail-subtasks">
              <div class="results-title">关联子任务 ({{ detail.subTasks.length }})</div>
              <div
                v-for="sub in detail.subTasks"
                :key="sub.id"
                class="subtask-card"
                @click="handleJumpToTask(sub.id)"
              >
                <div class="subtask-top">
                  <span class="subtask-type">{{
                    taskTypeLabel(sub.taskType) || sub.taskType
                  }}</span>
                  <span class="task-status" :class="statusClass(sub.status)">
                    <span class="status-dot"></span>
                    {{ statusLabel(sub.status) }}
                  </span>
                </div>
                <div class="subtask-prompt">{{ sub.userPrompt }}</div>
                <div class="subtask-bottom">
                  <span class="task-meta">#{{ sub.id }}</span>
                  <span class="task-meta">{{ formatDateTime(sub.createTime) }}</span>
                </div>
              </div>
            </div>

            <div
              v-if="detail.status === 'SUCCESS' && (!detail.results || detail.results.length === 0)"
              class="result-empty-tip"
            >
              该任务没有保存生成结果（历史任务仅保留任务信息）。如需保留内容，请回到对应功能页重新生成后复制或下载保存。
            </div>

            <div v-if="detail.results && detail.results.length" class="detail-results">
              <div class="results-title">生成结果</div>
              <div v-for="(r, i) in detail.results" :key="i" class="result-item">
                <template v-if="isVideoAgentScript(detail) && r.content">
                  <VideoAgentScriptDetail :content="r.content" />
                </template>
                <template v-else>
                  <div v-if="r.content" class="result-actions">
                    <el-button size="small" plain @click="copyResult(r)">复制内容</el-button>
                    <el-button size="small" plain @click="goAuditResult(r)">送审</el-button>
                    <template v-if="detail.platform === '小红书'">
                      <el-button size="small" plain @click="openXhsPreview(r)">笔记预览</el-button>
                      <el-button size="small" type="primary" plain @click="openXhsReview(r)"
                        >发布前质检</el-button
                      >
                    </template>
                  </div>
                  <div v-if="r.content" class="markdown-body" v-html="toHtml(r.content)"></div>
                  <div v-if="r.audioUrl" class="audio-block">
                    <audio :src="r.audioUrl" controls preload="metadata" class="result-audio"></audio>
                    <a :href="r.audioUrl" target="_blank" rel="noopener" class="download-link"
                      >下载音频</a
                    >
                  </div>
                  <div v-if="r.imageUrls && r.imageUrls.length" class="image-list">
                    <div class="image-actions">
                      <el-button size="small" plain @click="downloadResultImages(r)"
                        >下载全部图片</el-button
                      >
                    </div>
                    <el-image
                      v-for="(url, j) in r.imageUrls"
                      :key="j"
                      :src="url"
                      :preview-src-list="r.imageUrls"
                      :initial-index="j"
                      fit="cover"
                      class="result-img"
                    />
                  </div>
                  <div v-if="r.videoUrl" class="video-block">
                    <video
                      :src="r.videoUrl"
                      controls
                      class="result-video"
                      :poster="r.coverUrl || undefined"
                    ></video>
                    <a :href="r.videoUrl" target="_blank" rel="noopener" class="download-link"
                      >下载视频</a
                    >
                  </div>
                </template>
              </div>
            </div>

            <ResultFeedback v-if="detail.id" :task-id="detail.id" />
          </template>
        </div>
      </div>
    </el-drawer>

    <el-drawer
      v-model="xhsReviewVisible"
      class="resizable-drawer"
      title="小红书发布前质检"
      size="min(560px, 94vw)"
      direction="rtl"
      resizable
    >
      <XhsReviewPanel
        v-if="xhsReviewVisible"
        :title="xhsReviewPayload.title"
        :body="xhsReviewPayload.body"
        :tags="xhsReviewPayload.tags"
        @apply="applyXhsRewrite"
      />
    </el-drawer>

    <el-drawer
      v-model="xhsPreviewVisible"
      class="resizable-drawer"
      title="小红书笔记预览"
      size="min(520px, 94vw)"
      direction="rtl"
      resizable
    >
      <div v-if="xhsPreviewVisible" class="xhs-preview-drawer">
        <XhsNotePreview
          :title="xhsPreviewPayload.title"
          :body="xhsPreviewPayload.body"
          :tags="xhsPreviewPayload.tags"
          :images="xhsPreviewPayload.images"
        />
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.history-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.page-inner {
  max-width: 760px;
  margin: 0 auto;
}

.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 28px;
}

.page-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0;
}

.filters {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.ds-select {
  height: 34px;
  padding: 0 12px;
  font-size: 13px;
  color: var(--ds-text);
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 8px;
  outline: none;
  cursor: pointer;
  transition: border-color 0.2s;
}

.ds-select:hover {
  border-color: #c0c0c0;
}

.ds-select:focus {
  border-color: var(--ds-primary);
}

.ds-btn {
  height: 34px;
  padding: 0 16px;
  font-size: 13px;
  font-weight: 500;
  color: #fff;
  background: var(--ds-primary);
  border: none;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.2s;
}

.ds-btn:hover {
  background: var(--ds-primary-light);
}

.ds-btn.ghost {
  color: var(--ds-text-secondary);
  background: #fff;
  border: 1px solid var(--ds-border);
}

.ds-btn.ghost:hover {
  background: var(--ds-bg-page);
}

.ds-btn.danger {
  color: var(--ds-danger);
  background: #fff;
  border: 1px solid rgba(192, 74, 58, 0.4);
}

.ds-btn.danger:hover:not(:disabled) {
  background: rgba(192, 74, 58, 0.08);
}

.ds-btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

/* 批量操作工具栏 */
.batch-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  padding: 10px 14px;
  margin-bottom: 12px;
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
}

.select-all {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--ds-text-secondary);
  cursor: pointer;
  user-select: none;
}

.task-check,
.select-all input {
  width: 15px;
  height: 15px;
  cursor: pointer;
  accent-color: var(--ds-primary);
}

.selected-count {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.toolbar-actions {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 8px;
}

.task-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 200px;
}

.empty-state {
  text-align: center;
  padding: 80px 0;
  color: var(--ds-text-tertiary);
  font-size: 14px;
}

.task-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  padding: 18px 22px;
  cursor: pointer;
  transition: all 0.2s;
}

.task-card:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow-hover);
  transform: translateY(-1px);
}

.task-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.task-top-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.task-platform {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-primary);
}

.task-status {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  font-weight: 500;
}

.status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}

.task-status.pending {
  color: #909399;
}
.task-status.pending .status-dot {
  background: #909399;
}
.task-status.running {
  color: #e6a23c;
}
.task-status.running .status-dot {
  background: #e6a23c;
}
.task-status.success {
  color: #52c41a;
}
.task-status.success .status-dot {
  background: #52c41a;
}
.task-status.failed {
  color: #f56c6c;
}
.task-status.failed .status-dot {
  background: #f56c6c;
}
.task-status.cancelled {
  color: var(--ds-text-tertiary);
}
.task-status.cancelled .status-dot {
  background: var(--ds-text-tertiary);
}

.task-brand {
  font-size: 15px;
  font-weight: 500;
  color: var(--ds-text);
  margin-bottom: 10px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.task-prompt {
  font-size: 14px;
  color: var(--ds-text-secondary);
  margin-bottom: 10px;
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  line-height: 1.5;
}

.task-card-bottom {
  display: flex;
  align-items: center;
  gap: 20px;
}

.task-tool-btn {
  margin-left: auto;
  padding: 2px 10px;
  font-size: 12px;
  color: var(--ds-primary);
  background: transparent;
  border: 1px solid rgba(212, 168, 87, 0.45);
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.task-tool-btn:hover {
  background: rgba(212, 168, 87, 0.1);
  border-color: var(--ds-primary);
}

.task-tool-btn + .task-retry-btn,
.task-tool-btn + .task-cancel-btn,
.task-retry-btn + .task-cancel-btn {
  margin-left: 0;
}

.task-retry-btn {
  margin-left: auto;
  padding: 2px 10px;
  font-size: 12px;
  color: var(--ds-primary-dark);
  background: transparent;
  border: 1px solid rgba(212, 168, 87, 0.5);
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.task-retry-btn:hover:not(:disabled) {
  background: rgba(212, 168, 87, 0.12);
  border-color: var(--ds-primary);
}

.task-retry-btn:disabled {
  color: var(--ds-text-tertiary);
  border-color: var(--ds-border);
  cursor: not-allowed;
}

.task-cancel-btn {
  margin-left: auto;
  padding: 2px 10px;
  font-size: 12px;
  color: var(--ds-danger);
  background: transparent;
  border: 1px solid rgba(192, 74, 58, 0.35);
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.task-cancel-btn:hover:not(:disabled) {
  background: rgba(192, 74, 58, 0.08);
  border-color: var(--ds-danger);
}

.task-cancel-btn:disabled {
  color: var(--ds-text-tertiary);
  border-color: var(--ds-border);
  cursor: not-allowed;
}

.task-meta {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.pagination {
  margin-top: 28px;
  display: flex;
  justify-content: flex-end;
}

.drawer-content {
  height: 100%;
  display: flex;
  flex-direction: column;
}

.drawer-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 20px 24px;
  border-bottom: 1px solid var(--ds-border);
}

.drawer-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text);
}

.drawer-close {
  font-size: 16px;
  color: var(--ds-text-tertiary);
  cursor: pointer;
  transition: color 0.2s;
}

.drawer-close:hover {
  color: var(--ds-text);
}

.drawer-body {
  flex: 1;
  overflow-y: auto;
  padding: 24px;
}

.drawer-body > template,
.drawer-body > .detail-meta,
.drawer-body > .detail-results {
  max-width: 960px;
  margin-left: auto;
  margin-right: auto;
}

.detail-results {
  max-width: 960px;
  margin-left: auto;
  margin-right: auto;
}

.detail-meta {
  max-width: 960px;
  margin-left: auto;
  margin-right: auto;
}

.detail-meta {
  margin-bottom: 28px;
}

.meta-row {
  display: flex;
  padding: 10px 0;
  border-bottom: 1px solid var(--ds-border);
}

.meta-label {
  width: 80px;
  flex-shrink: 0;
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.meta-value {
  flex: 1;
  font-size: 14px;
  color: var(--ds-text);
  word-break: break-word;
  line-height: 1.6;
}

.meta-value.error {
  color: #f56c6c;
}

.detail-results {
  margin-top: 8px;
}

.results-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 16px;
}

.result-item {
  margin-bottom: 24px;
  padding-bottom: 20px;
  border-bottom: 1px solid var(--ds-border);
}

.result-item:last-child {
  border-bottom: none;
  margin-bottom: 0;
  padding-bottom: 0;
}

.result-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-bottom: 10px;
}

.result-empty-tip {
  max-width: 960px;
  margin: 8px auto 0;
  padding: 14px 18px;
  font-size: 13px;
  color: var(--ds-text-secondary);
  background: var(--ds-bg-page);
  border: 1px dashed var(--ds-border);
  border-radius: 10px;
  line-height: 1.7;
}

.audio-block {
  margin-top: 12px;
}

.result-audio {
  width: 100%;
  max-width: 520px;
  display: block;
}

.xhs-preview-drawer {
  display: flex;
  justify-content: center;
  padding: 8px 0 24px;
}

.markdown-body {
  padding: 18px 20px;
  background: var(--ds-bg-page);
  border-radius: 10px;
  line-height: 1.85;
  color: var(--ds-text);
  word-break: break-word;
  font-size: 14px;
}

.markdown-body :deep(h1),
.markdown-body :deep(h2),
.markdown-body :deep(h3) {
  margin: 14px 0 8px;
  font-weight: 600;
}

.markdown-body :deep(ul),
.markdown-body :deep(ol) {
  padding-left: 22px;
  margin: 8px 0;
}

.markdown-body :deep(p) {
  margin: 8px 0;
}

.image-list {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 16px;
  margin-top: 14px;
}

/* 图片下载操作独占一行，避免打乱图片网格 */
.image-actions {
  grid-column: 1 / -1;
}

.result-img {
  width: 100%;
  aspect-ratio: 4 / 3;
  border-radius: 10px;
  border: 1px solid var(--ds-border);
  cursor: zoom-in;
}

.video-block {
  margin-top: 12px;
}

.result-video {
  width: 100%;
  border-radius: 10px;
  background: #000;
}

.download-link {
  display: inline-block;
  margin-top: 8px;
  color: var(--ds-primary);
  font-size: 13px;
}

.task-type-tag {
  display: inline-block;
  padding: 1px 8px;
  font-size: 11px;
  font-weight: 500;
  color: var(--ds-primary);
  background: rgba(212, 168, 87, 0.1);
  border-radius: 4px;
}

.task-parent-link {
  display: inline-block;
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--ds-primary);
  cursor: pointer;
}

.task-parent-link:hover {
  text-decoration: underline;
}

.task-link {
  color: var(--ds-primary);
  cursor: pointer;
  text-decoration: underline;
}

.detail-subtasks {
  max-width: 960px;
  margin: 24px auto 0;
}

.subtask-card {
  background: var(--ds-bg-page);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  padding: 12px 16px;
  margin-bottom: 10px;
  cursor: pointer;
  transition: all 0.2s;
}

.subtask-card:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow-hover);
}

.subtask-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.subtask-type {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-primary);
}

.subtask-prompt {
  font-size: 13px;
  color: var(--ds-text-secondary);
  margin-bottom: 6px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.subtask-bottom {
  display: flex;
  gap: 16px;
}
</style>
