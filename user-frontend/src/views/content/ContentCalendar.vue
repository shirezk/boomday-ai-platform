<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getCalendarEvents,
  reschedulePublish,
  executePublish,
  cancelPublish,
  pausePublish,
  resumePublish,
  copyPublish
} from '../../api/publish'

const currentDate = ref(new Date())
const router = useRouter()
const events = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const rescheduleVisible = ref(false)
const selectedEvent = ref(null)
const newScheduledAt = ref('')
const retrying = ref(false)
const actionLoading = ref('')
// 记录已展开的日期，支持查看当日全部排期
const expandedDays = ref({})

const eventMap = computed(() => {
  const map = {}
  events.value.forEach((ev) => {
    if (ev.scheduledAt) {
      const day = String(ev.scheduledAt).substring(0, 10) // YYYY-MM-DD
      if (!map[day]) map[day] = []
      map[day].push(ev)
    }
  })
  return map
})

const platformEmoji = (platform) => {
  const map = {
    douyin: '🎵',
    rednote: '📕',
    bilibili: '📺',
    wechat_mp: '💬',
    wechat_video: '📹',
    kuaishou: '⚡',
    tiktok: '🎶',
    youtube: '▶️',
    facebook: '👍',
    instagram: '📷',
    threads: '🧵',
    twitter: '✖️',
    pinterest: '📌',
    linkedin: '💼'
  }
  return map[platform] || '📢'
}

const statusColor = (status) => {
  const map = {
    pending: '#f59e0b',
    publishing: '#3b82f6',
    completed: '#10b981',
    partial_success: '#f97316',
    failed: '#ef4444',
    paused: '#8b5cf6',
    cancelled: '#94a3b8'
  }
  return map[status] || '#94a3b8'
}

const statusText = (status) => {
  const map = {
    pending: '待发布',
    publishing: '发布中',
    completed: '已完成',
    partial_success: '部分成功',
    failed: '失败',
    paused: '已暂停',
    cancelled: '已取消'
  }
  return map[status] || status
}

const auditText = (status) => {
  const map = { pending: '待审核', passed: '审核通过', rejected: '审核拒绝' }
  return map[status] || status
}

const truncate = (s, n) => (s && s.length > n ? s.substring(0, n) + '...' : s || '')

const formatTime = (t) => {
  if (!t) return '-'
  return String(t).replace('T', ' ').slice(0, 16)
}

// 当日是否还有未展示的排期
const hiddenCount = (day) => Math.max(0, (eventMap.value[day]?.length || 0) - 3)
const isExpanded = (day) => !!expandedDays.value[day]
const dayEvents = (day) => {
  const list = eventMap.value[day] || []
  return isExpanded(day) ? list : list.slice(0, 3)
}
// 展开 / 收起当日全部排期
const toggleDay = (day) => {
  expandedDays.value = { ...expandedDays.value, [day]: !expandedDays.value[day] }
}

// 详情可用操作判断
const canPause = computed(() => selectedEvent.value?.status === 'pending')
const canResume = computed(() => selectedEvent.value?.status === 'paused')
const canCancel = computed(
  () => selectedEvent.value?.status === 'pending' || selectedEvent.value?.status === 'paused'
)
const canRetry = computed(
  () => selectedEvent.value?.status === 'failed'
)
const canReschedule = computed(() => {
  const status = selectedEvent.value?.status
  return status === 'pending' || status === 'paused' || status === 'failed'
})

const fetchEvents = async () => {
  const d = currentDate.value
  const year = d.getFullYear()
  const month = d.getMonth() + 1
  loading.value = true
  try {
    const data = await getCalendarEvents(year, month)
    events.value = Array.isArray(data) ? data : data?.data || []
  } catch (e) {
    events.value = []
  } finally {
    loading.value = false
  }
}

watch(currentDate, fetchEvents)
onMounted(fetchEvents)

const showEventDetail = (ev) => {
  selectedEvent.value = ev
  dialogVisible.value = true
}

// 暂停 / 恢复 / 取消 / 复制
const handleAction = async (action) => {
  if (!selectedEvent.value) return
  const flowId = selectedEvent.value.id
  if (action === 'cancel') {
    try {
      await ElMessageBox.confirm('确认取消该发布任务？取消后不可恢复。', '取消发布', {
        confirmButtonText: '确认取消',
        cancelButtonText: '再想想',
        type: 'warning'
      })
    } catch (e) {
      return
    }
  }
  actionLoading.value = action
  try {
    if (action === 'pause') {
      await pausePublish(flowId)
      ElMessage.success('已暂停，调度器将不再执行该任务')
    } else if (action === 'resume') {
      await resumePublish(flowId)
      ElMessage.success('已恢复为待发布')
    } else if (action === 'cancel') {
      await cancelPublish(flowId)
      ElMessage.success('已取消该发布任务')
    } else if (action === 'copy') {
      const newId = await copyPublish(flowId)
      ElMessage.success(`已复制为新的发布任务 #${newId}`)
      await fetchEvents()
      return
    }
    dialogVisible.value = false
    await fetchEvents()
  } catch (e) {
    // 错误由拦截器提示
  } finally {
    actionLoading.value = ''
  }
}

const openReschedule = () => {
  dialogVisible.value = false
  newScheduledAt.value = ''
  rescheduleVisible.value = true
}

const handleRetry = async () => {
  if (!selectedEvent.value) return
  retrying.value = true
  try {
    await executePublish(selectedEvent.value.id)
    ElMessage.success('已触发重试，未成功的平台将重新发布')
    dialogVisible.value = false
    await fetchEvents()
  } catch (e) {
    // 错误由拦截器提示
  } finally {
    retrying.value = false
  }
}

const handleRescheduleClick = async () => {
  try {
    await ElMessageBox.confirm('确认要修改该发布任务的计划时间吗？', '改期确认', {
      confirmButtonText: '继续',
      cancelButtonText: '取消',
      type: 'warning'
    })
    openReschedule()
  } catch (e) {
    // 用户取消
  }
}

const handleReschedule = async () => {
  if (!newScheduledAt.value) {
    ElMessage.warning('请选择新的发布时间')
    return
  }
  try {
    await reschedulePublish(selectedEvent.value.id, newScheduledAt.value)
    ElMessage.success('改期成功')
    rescheduleVisible.value = false
    fetchEvents()
  } catch (e) {
    // 错误由拦截器处理
  }
}
</script>

<template>
  <div class="content-calendar">
    <div class="page-header">
      <div>
        <h1 class="page-title">内容日历</h1>
        <p class="page-desc">查看和管理已计划的发布任务</p>
      </div>
      <el-button type="primary" plain @click="router.push('/publish')">前往发布中心</el-button>
    </div>

    <!-- 状态图例 -->
    <div class="legend-bar">
      <div class="legend-item">
        <span class="legend-dot" style="background: #f59e0b"></span>
        <span class="legend-text">待发布</span>
      </div>
      <div class="legend-item">
        <span class="legend-dot" style="background: #3b82f6"></span>
        <span class="legend-text">发布中</span>
      </div>
      <div class="legend-item">
        <span class="legend-dot" style="background: #10b981"></span>
        <span class="legend-text">已完成</span>
      </div>
      <div class="legend-item">
        <span class="legend-dot" style="background: #f97316"></span>
        <span class="legend-text">部分成功</span>
      </div>
      <div class="legend-item">
        <span class="legend-dot" style="background: #ef4444"></span>
        <span class="legend-text">失败</span>
      </div>
      <div class="legend-item">
        <span class="legend-dot" style="background: #8b5cf6"></span>
        <span class="legend-text">已暂停</span>
      </div>
      <div class="legend-item">
        <span class="legend-dot" style="background: #94a3b8"></span>
        <span class="legend-text">已取消</span>
      </div>
    </div>

    <div v-loading="loading" class="calendar-wrap">
      <el-calendar v-model="currentDate">
        <template #date-cell="{ data }">
          <div class="cal-cell" :class="data.type">
            <div class="cal-day">{{ data.day.split('-').pop() }}</div>
            <div v-if="eventMap[data.day] && eventMap[data.day].length" class="cal-events">
              <div
                v-for="ev in dayEvents(data.day)"
                :key="ev.id"
                class="cal-event"
                @click.stop="showEventDetail(ev)"
              >
                <span class="ev-emoji">{{
                  platformEmoji((ev.platforms && ev.platforms[0]) || '')
                }}</span>
                <span class="ev-title">{{ truncate(ev.title || '未命名', 10) }}</span>
                <span class="ev-dot" :style="{ background: statusColor(ev.status) }"></span>
              </div>
              <div
                v-if="hiddenCount(data.day) > 0 || isExpanded(data.day)"
                class="cal-more"
                @click.stop="toggleDay(data.day)"
              >
                {{ isExpanded(data.day) ? '收起' : `+${hiddenCount(data.day)} more` }}
              </div>
            </div>
          </div>
        </template>
      </el-calendar>
    </div>

    <!-- 任务详情对话框 -->
    <el-dialog v-model="dialogVisible" title="发布任务详情" width="min(520px, 94vw)" class="resizable-dialog" destroy-on-close>
      <div v-if="selectedEvent" class="detail-body">
        <div class="detail-row">
          <span class="detail-label">标题</span>
          <span class="detail-value">{{ selectedEvent.title || '（未命名）' }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">计划时间</span>
          <span class="detail-value">{{ formatTime(selectedEvent.scheduledAt) }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">状态</span>
          <span class="detail-status">
            <span
              class="status-dot"
              :style="{ background: statusColor(selectedEvent.status) }"
            ></span>
            {{ statusText(selectedEvent.status) }}
            <span v-if="selectedEvent.auditStatus" class="audit-text">
              · {{ auditText(selectedEvent.auditStatus) }}
            </span>
          </span>
        </div>
        <div class="detail-row detail-row-platforms">
          <span class="detail-label">平台</span>
          <div class="platform-list">
            <span v-for="p in selectedEvent.platforms || []" :key="p" class="platform-chip">
              {{ platformEmoji(p) }} {{ p }}
            </span>
            <span v-if="!(selectedEvent.platforms && selectedEvent.platforms.length)" class="muted"
              >-</span
            >
          </div>
        </div>
        <div class="detail-row detail-row-body">
          <span class="detail-label">正文</span>
          <div class="detail-body-text">{{ selectedEvent.body || '（无正文）' }}</div>
        </div>
        <div class="detail-row">
          <span class="detail-label">来源</span>
          <div class="source-links">
            <template v-if="selectedEvent.sourceLinks && selectedEvent.sourceLinks.length">
              <a
                v-for="(link, idx) in selectedEvent.sourceLinks"
                :key="idx"
                :href="link.url"
                target="_blank"
                rel="noopener"
                class="source-link"
              >
                {{ platformEmoji(link.platform) }} {{ link.platform }} 原帖
              </a>
            </template>
            <router-link v-else to="/drafts" class="source-link">
              未找到原帖，前往草稿箱查看 / 编辑
            </router-link>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="dialogVisible = false">关闭</el-button>
        <el-button
          v-if="canPause"
          :loading="actionLoading === 'pause'"
          @click="handleAction('pause')"
          >暂停</el-button
        >
        <el-button
          v-if="canResume"
          :loading="actionLoading === 'resume'"
          @click="handleAction('resume')"
          >恢复</el-button
        >
        <el-button
          v-if="canCancel"
          type="danger"
          plain
          :loading="actionLoading === 'cancel'"
          @click="handleAction('cancel')"
          >取消</el-button
        >
        <el-button v-if="canRetry" type="warning" :loading="retrying" @click="handleRetry"
          >重试</el-button
        >
        <el-button :loading="actionLoading === 'copy'" @click="handleAction('copy')">复制</el-button>
        <el-button v-if="canReschedule" type="primary" @click="handleRescheduleClick"
          >改期</el-button
        >
      </template>
    </el-dialog>

    <!-- 改期对话框 -->
    <el-dialog v-model="rescheduleVisible" title="修改发布时间" width="min(440px, 94vw)" destroy-on-close>
      <div class="reschedule-body">
        <div v-if="selectedEvent" class="reschedule-tip">
          当前任务：{{ truncate(selectedEvent.title || '未命名', 20) }}
        </div>
        <div class="reschedule-form">
          <label class="form-label">新的发布时间</label>
          <el-date-picker
            v-model="newScheduledAt"
            type="datetime"
            placeholder="选择新的发布时间"
            format="YYYY-MM-DD HH:mm"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </div>
      </div>
      <template #footer>
        <el-button @click="rescheduleVisible = false">取消</el-button>
        <el-button type="primary" @click="handleReschedule">确认改期</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.content-calendar {
  max-width: 1440px;
  margin: 0 auto;
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .content-calendar {
    padding: 24px 24px 60px;
  }
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 24px;
}

.page-title {
  font-family: var(--ds-font-display, 'Fraunces', 'Noto Serif SC', serif);
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text, #1a1814);
  letter-spacing: -0.02em;
  margin: 0 0 8px;
}

.page-desc {
  font-size: 14px;
  color: var(--ds-text-tertiary, #9a9483);
  line-height: 1.6;
  margin: 0;
}

/* 图例 */
.legend-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 20px;
  align-items: center;
  padding: 12px 16px;
  margin-bottom: 16px;
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border, #ebe5d6);
  border-radius: 12px;
  box-shadow: var(--ds-shadow, 0 1px 2px rgba(26, 24, 20, 0.04));
}

.legend-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.legend-dot {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 50%;
}

.legend-text {
  font-size: 13px;
  color: var(--ds-text-secondary, #5c5648);
}

/* 日历容器 */
.calendar-wrap {
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border, #ebe5d6);
  border-radius: 14px;
  overflow: hidden;
  box-shadow: var(
    --ds-shadow,
    0 1px 2px rgba(26, 24, 20, 0.04),
    0 8px 24px -12px rgba(26, 24, 20, 0.12)
  );
}

/* el-calendar 整体调整 */
.calendar-wrap :deep(.el-calendar) {
  --el-calendar-border: var(--ds-border, #ebe5d6);
}

.calendar-wrap :deep(.el-calendar__header) {
  padding: 16px 20px;
  border-bottom: 1px solid var(--ds-border, #ebe5d6);
}

.calendar-wrap :deep(.el-calendar__title) {
  font-family: var(--ds-font-display, 'Fraunces', 'Noto Serif SC', serif);
  font-weight: 700;
  color: var(--ds-text, #1a1814);
}

.calendar-wrap :deep(.el-calendar-table) {
  table-layout: fixed;
}

.calendar-wrap :deep(.el-calendar-table .el-calendar-day) {
  height: auto;
  min-height: 96px;
  padding: 0;
}

.calendar-wrap :deep(.el-calendar-table .el-calendar-day:hover) {
  background: rgba(212, 168, 87, 0.04);
}

/* 单元格 */
.cal-cell {
  height: 100%;
  min-height: 88px;
  padding: 6px 8px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  box-sizing: border-box;
}

.cal-day {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text, #1a1814);
  line-height: 1.2;
}

.cal-cell.prev-month .cal-day,
.cal-cell.next-month .cal-day {
  color: var(--ds-text-tertiary, #c8c2b3);
}

.cal-events {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.cal-event {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 2px 6px;
  border-radius: 6px;
  background: var(--ds-bg-page, #f5f0e2);
  cursor: pointer;
  transition: background 0.18s ease;
  overflow: hidden;
}

.cal-event:hover {
  background: rgba(212, 168, 87, 0.16);
}

.ev-emoji {
  font-size: 12px;
  line-height: 1;
  flex-shrink: 0;
}

.ev-title {
  flex: 1;
  font-size: 12px;
  color: var(--ds-text-secondary, #5c5648);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  line-height: 1.4;
}

.ev-dot {
  display: inline-block;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex-shrink: 0;
}

.cal-more {
  font-size: 11px;
  color: var(--ds-text-tertiary, #9a9483);
  padding-left: 6px;
  line-height: 1.4;
  cursor: pointer;
}

.cal-more:hover {
  color: var(--ds-primary-dark, #b89042);
  text-decoration: underline;
}

/* 详情对话框 */
.detail-body {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 4px 2px;
}

.detail-row {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  font-size: 14px;
}

.detail-label {
  color: var(--ds-text-tertiary, #9a9483);
  min-width: 72px;
  flex-shrink: 0;
  font-size: 13px;
  padding-top: 2px;
}

.detail-value {
  color: var(--ds-text, #1a1814);
  font-weight: 500;
  flex: 1;
  word-break: break-all;
}

.detail-status {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--ds-text, #1a1814);
  font-weight: 500;
}

.audit-text {
  font-size: 12px;
  font-weight: 500;
  color: var(--ds-text-tertiary, #9a9483);
}

.status-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.detail-row-platforms {
  align-items: flex-start;
}

/* 正文预览 */
.detail-body-text {
  flex: 1;
  max-height: 180px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--ds-bg-page, #f5f0e2);
  color: var(--ds-text-secondary, #5c5648);
  font-weight: 400;
  font-size: 13px;
  line-height: 1.6;
}

/* 来源链接 */
.source-links {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  flex: 1;
}

.source-link {
  font-size: 13px;
  color: var(--ds-primary-dark, #b89042);
  text-decoration: none;
}

.source-link:hover {
  text-decoration: underline;
}

.platform-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  flex: 1;
}

.platform-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 10px;
  font-size: 12px;
  border-radius: 999px;
  background: rgba(212, 168, 87, 0.1);
  border: 1px solid rgba(212, 168, 87, 0.3);
  color: var(--ds-primary-dark, #b89042);
  font-weight: 500;
}

.muted {
  color: var(--ds-text-tertiary, #9a9483);
}

/* 改期对话框 */
.reschedule-body {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 4px 2px;
}

.reschedule-tip {
  padding: 10px 12px;
  background: rgba(212, 168, 87, 0.08);
  border: 1px dashed rgba(212, 168, 87, 0.4);
  border-radius: 10px;
  font-size: 13px;
  color: var(--ds-primary-dark, #b89042);
}

.reschedule-form {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.form-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary, #5c5648);
}

@media (max-width: 640px) {
  .content-calendar {
    padding: 20px 16px;
  }
  .calendar-wrap :deep(.el-calendar-table .el-calendar-day) {
    min-height: 72px;
  }
  .ev-title {
    font-size: 11px;
  }
}
</style>
