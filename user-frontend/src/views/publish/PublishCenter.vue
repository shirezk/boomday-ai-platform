<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  listPublishes,
  getPublishStatus,
  executePublish,
  cancelPublish,
  pausePublish,
  resumePublish,
  getCalendarEvents,
  reschedulePublish
} from '../../api/publish'
import { listAccounts, listPlatforms } from '../../api/account'
import request from '../../utils/request'

/* ============================================================
 * 发布中心
 * - 发布记录：分页列表、状态筛选、详情、执行/重试、暂停/恢复、取消、改期
 * - 发布日历：按月加载定时发布计划
 * - 平台账号：展示已授权账号与授权状态
 * ========================================================== */

const router = useRouter()

const activeTab = ref('records')

/* ---------- 平台元数据与名称映射 ---------- */
const platformMeta = ref([])
const platformMetaLoaded = ref(false)

const PLATFORM_FALLBACK_NAMES = {
  xhs: '小红书',
  xiaohongshu: '小红书',
  douyin: '抖音',
  bilibili: 'B站',
  wechat: '公众号',
  weixin: '公众号',
  weibo: '微博',
  zhihu: '知乎',
  kuaishou: '快手',
  toutiao: '头条',
  youtube: 'YouTube',
  tiktok: 'TikTok',
  instagram: 'Instagram',
  facebook: 'Facebook'
}

const platformName = (code) => {
  if (!code) return '-'
  const meta = platformMeta.value.find((p) => p.platformCode === code)
  return meta?.name || PLATFORM_FALLBACK_NAMES[code] || code
}

// 已授权平台集合，用于列表中的未授权提示
const authorizedCodes = computed(
  () =>
    new Set(
      platformMeta.value.filter((p) => p.authorized).map((p) => p.platformCode)
    )
)

const isPlatformAuthorized = (code) => authorizedCodes.value.has(code)

const loadPlatformMeta = async () => {
  try {
    platformMeta.value = (await listPlatforms()) || []
    platformMetaLoaded.value = true
  } catch (e) {
    platformMeta.value = []
  }
}

/* ---------- 状态文案 ---------- */
const statusMeta = (status) => {
  switch ((status || '').toLowerCase()) {
    case 'completed':
    case 'success':
      return { label: '已完成', type: 'success' }
    case 'publishing':
    case 'running':
      return { label: '发布中', type: 'warning' }
    case 'partial_success':
      return { label: '部分成功', type: 'warning' }
    case 'failed':
      return { label: '失败', type: 'danger' }
    case 'paused':
      return { label: '已暂停', type: 'info' }
    case 'cancelled':
      return { label: '已取消', type: 'info' }
    case 'pending':
    default:
      return { label: '待发布', type: 'info' }
  }
}

const auditMeta = (status) => {
  switch ((status || '').toLowerCase()) {
    case 'passed':
      return { label: '审核通过', type: 'success' }
    case 'rejected':
      return { label: '审核拒绝', type: 'danger' }
    case 'pending':
      return { label: '待审核', type: 'warning' }
    default:
      return null
  }
}

const recordStatusMeta = (status) => {
  switch ((status || '').toLowerCase()) {
    case 'success':
      return { label: '成功', type: 'success' }
    case 'failed':
      return { label: '失败', type: 'danger' }
    case 'pending':
    default:
      return { label: '处理中', type: 'info' }
  }
}

const statusOptions = [
  { value: 'pending', label: '待发布' },
  { value: 'publishing', label: '发布中' },
  { value: 'paused', label: '已暂停' },
  { value: 'completed', label: '已完成' },
  { value: 'partial_success', label: '部分成功' },
  { value: 'failed', label: '失败' },
  { value: 'cancelled', label: '已取消' }
]

const formatTime = (t) => {
  if (!t) return '-'
  return String(t).replace('T', ' ').slice(0, 19)
}

const formatNumber = (v) => {
  if (v === null || v === undefined || v === '') return '—'
  const n = Number(v)
  return isFinite(n) ? n.toLocaleString('zh-CN') : '—'
}

const formatRoi = (v) => {
  if (v === null || v === undefined || v === '') return '—'
  const n = Number(v)
  return isFinite(n) ? n.toFixed(2) : '—'
}

/* ---------- 发布记录列表 ---------- */
const listLoading = ref(false)
const flows = ref([])
const total = ref(0)
const page = reactive({ current: 1, size: 10 })
const statusFilter = ref('')
const actionLoadingId = ref(null)

const visibleFlows = computed(() => {
  if (!statusFilter.value) return flows.value
  return flows.value.filter(
    (f) => (f.status || '').toLowerCase() === statusFilter.value
  )
})

// 当前页存在未授权平台时给出整体提示
const unauthorizedPlatforms = computed(() => {
  if (!platformMetaLoaded.value) return []
  const set = new Set()
  for (const flow of visibleFlows.value) {
    for (const p of flow.platforms || []) {
      if (!authorizedCodes.value.has(p)) set.add(p)
    }
  }
  return Array.from(set)
})

/* ---------- 内容指标（接口可能尚未上线，失败静默降级） ---------- */
const metricsMap = ref({})
const metricsFailed = ref(false)

const loadMetrics = async () => {
  const ids = []
  for (const flow of flows.value) {
    for (const record of flow.records || []) {
      if (record && record.id != null) ids.push(record.id)
    }
  }
  if (!ids.length) {
    metricsMap.value = {}
    metricsFailed.value = false
    return
  }
  try {
    const data = await request({
      url: '/user/content-metrics/by-publish-records',
      method: 'get',
      params: { ids: ids.join(',') },
      silent: true
    })
    const map = {}
    for (const item of data || []) {
      if (item && item.publishRecordId != null) {
        map[item.publishRecordId] = item
      }
    }
    metricsMap.value = map
    metricsFailed.value = false
  } catch (e) {
    // 指标服务不可用时不影响发布记录展示
    metricsMap.value = {}
    metricsFailed.value = true
  }
}

const calcFlowMetrics = (flow) => {
  const list = (flow.records || [])
    .map((record) => metricsMap.value[record.id])
    .filter(Boolean)
  if (!list.length) return null
  const sum = (key) => list.reduce((acc, item) => acc + (Number(item[key]) || 0), 0)
  const impressions = sum('impressions')
  const interactions = sum('likes') + sum('comments') + sum('shares')
  const spend = sum('spend')
  const revenue = sum('revenue')
  const roiList = list
    .map((item) => Number(item.roi))
    .filter((v) => isFinite(v))
  let roi = null
  if (spend > 0) {
    roi = revenue / spend
  } else if (roiList.length) {
    roi = roiList.reduce((a, b) => a + b, 0) / roiList.length
  }
  return { impressions, interactions, roi }
}

const flowMetricsMap = computed(() => {
  const map = {}
  for (const flow of flows.value) {
    map[flow.id] = calcFlowMetrics(flow)
  }
  return map
})

/* ---------- 数据加载 ---------- */
const fetchFlows = async () => {
  listLoading.value = true
  try {
    const data = await listPublishes({ page: page.current, size: page.size })
    flows.value = (data && data.records) || []
    total.value = (data && data.total) || 0
    await loadMetrics()
  } catch (e) {
    flows.value = []
    total.value = 0
    metricsMap.value = {}
  } finally {
    listLoading.value = false
  }
}

const refreshData = async () => {
  await fetchFlows()
  if (activeTab.value === 'calendar') {
    await loadCalendar()
  }
}

const handlePageChange = (p) => {
  page.current = p
  fetchFlows()
}

const handleSizeChange = (s) => {
  page.size = s
  page.current = 1
  fetchFlows()
}

/* ---------- 状态与操作可用性 ---------- */
const lower = (v) => (v || '').toLowerCase()
const canExecute = (row) => ['pending', 'failed', 'partial_success'].includes(lower(row.status))
const canPause = (row) => lower(row.status) === 'pending'
const canResume = (row) => lower(row.status) === 'paused'
const canCancel = (row) => ['pending', 'paused'].includes(lower(row.status))
const canReschedule = (row) => ['pending', 'paused', 'failed'].includes(lower(row.status))

/* ---------- 详情 ---------- */
const detailVisible = ref(false)
const detailLoading = ref(false)
const detailData = ref(null)

const handleViewDetail = async (row) => {
  detailVisible.value = true
  detailLoading.value = true
  detailData.value = null
  try {
    detailData.value = await getPublishStatus(row.id)
  } catch (e) {
    detailData.value = null
  } finally {
    detailLoading.value = false
  }
}

/* ---------- 执行 / 重试 ---------- */
const handleExecute = async (row) => {
  const isRetry = lower(row.status) !== 'pending'
  try {
    await ElMessageBox.confirm(
      isRetry ? '确认重试该发布流中未成功的平台？' : '确认立即触发该发布流的实际发布？',
      isRetry ? '重试发布' : '触发发布',
      { confirmButtonText: isRetry ? '确认重试' : '立即执行', cancelButtonText: '取消', type: 'info' }
    )
  } catch (e) {
    return
  }
  actionLoadingId.value = row.id
  try {
    await executePublish(row.id)
    ElMessage.success('已触发执行')
    await refreshData()
  } catch (e) {
    // 拦截器已提示
  } finally {
    actionLoadingId.value = null
  }
}

/* ---------- 暂停 / 恢复 / 取消 ---------- */
const handlePause = async (row) => {
  actionLoadingId.value = row.id
  try {
    await pausePublish(row.id)
    ElMessage.success('已暂停')
    await refreshData()
  } catch (e) {
    // 拦截器已提示
  } finally {
    actionLoadingId.value = null
  }
}

const handleResume = async (row) => {
  actionLoadingId.value = row.id
  try {
    await resumePublish(row.id)
    ElMessage.success('已恢复')
    await refreshData()
  } catch (e) {
    // 拦截器已提示
  } finally {
    actionLoadingId.value = null
  }
}

const handleCancel = async (row) => {
  try {
    await ElMessageBox.confirm('确认取消该发布流？取消后不可恢复。', '取消发布', {
      confirmButtonText: '确认取消',
      cancelButtonText: '再想想',
      type: 'warning'
    })
  } catch (e) {
    return
  }
  actionLoadingId.value = row.id
  try {
    await cancelPublish(row.id)
    ElMessage.success('已取消')
    await refreshData()
  } catch (e) {
    // 拦截器已提示
  } finally {
    actionLoadingId.value = null
  }
}

/* ---------- 改期 ---------- */
const rescheduleVisible = ref(false)
const rescheduleForm = reactive({ id: null, scheduledAt: null })

const disablePastDate = (d) => {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return d.getTime() < today.getTime()
}

const openReschedule = (row) => {
  rescheduleForm.id = row.id
  rescheduleForm.scheduledAt = row.scheduledAt || null
  rescheduleVisible.value = true
}

const submitReschedule = async () => {
  if (!rescheduleForm.scheduledAt) {
    ElMessage.warning('请选择新的发布时间')
    return
  }
  if (new Date(rescheduleForm.scheduledAt).getTime() <= Date.now()) {
    ElMessage.warning('发布时间需晚于当前时间')
    return
  }
  try {
    await reschedulePublish(rescheduleForm.id, rescheduleForm.scheduledAt)
    ElMessage.success('已改期')
    rescheduleVisible.value = false
    await refreshData()
  } catch (e) {
    // 拦截器已提示
  }
}

/* ---------- 发布日历 ---------- */
const monthValue = ref(formatMonth(new Date()))
const calendarLoading = ref(false)
const calendarEvents = ref([])

function formatMonth(date) {
  const pad = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}`
}

const loadCalendar = async () => {
  if (!monthValue.value) return
  const [year, month] = monthValue.value.split('-').map(Number)
  calendarLoading.value = true
  try {
    calendarEvents.value = (await getCalendarEvents(year, month)) || []
  } catch (e) {
    calendarEvents.value = []
  } finally {
    calendarLoading.value = false
  }
}

const shiftMonth = (delta) => {
  if (!monthValue.value) return
  const [year, month] = monthValue.value.split('-').map(Number)
  const d = new Date(year, month - 1 + delta, 1)
  monthValue.value = formatMonth(d)
  loadCalendar()
}

const weekdayLabel = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']

const calendarGroups = computed(() => {
  const map = new Map()
  for (const event of calendarEvents.value) {
    const date = String(event.scheduledAt || '').slice(0, 10) || '未定'
    if (!map.has(date)) map.set(date, [])
    map.get(date).push(event)
  }
  return Array.from(map.entries())
    .sort((a, b) => (a[0] < b[0] ? -1 : 1))
    .map(([date, events]) => {
      let label = date
      const d = new Date(String(date).replace(/-/g, '/'))
      if (!isNaN(d.getTime())) {
        label = `${date} ${weekdayLabel[d.getDay()]}`
      }
      return { date, label, events }
    })
})

/* ---------- 平台账号 ---------- */
const accountsLoading = ref(false)
const accounts = ref([])

const loadAccounts = async () => {
  accountsLoading.value = true
  try {
    accounts.value = (await listAccounts()) || []
  } catch (e) {
    accounts.value = []
  } finally {
    accountsLoading.value = false
  }
}

const handleTabChange = (name) => {
  if (name === 'calendar' && !calendarEvents.value.length) {
    loadCalendar()
  }
  if (name === 'accounts' && !accounts.value.length) {
    loadAccounts()
  }
}

onMounted(() => {
  loadPlatformMeta()
  fetchFlows()
})
</script>

<template>
  <div class="publish-center">
    <div class="page-inner">
      <div class="page-header">
        <div class="header-text">
          <h1 class="page-title">发布中心</h1>
          <p class="page-sub">统一管理多平台发布记录、发布日历与平台账号授权</p>
        </div>
        <el-button type="primary" class="new-btn" @click="router.push('/generate')">
          新建发布
        </el-button>
      </div>

      <el-tabs v-model="activeTab" class="publish-tabs" @tab-change="handleTabChange">
        <!-- ========== 发布记录 ========== -->
        <el-tab-pane label="发布记录" name="records">
          <div class="filter-bar">
            <el-select
              v-model="statusFilter"
              placeholder="全部状态"
              clearable
              size="small"
              style="width: 150px"
            >
              <el-option
                v-for="s in statusOptions"
                :key="s.value"
                :label="s.label"
                :value="s.value"
              />
            </el-select>
            <span class="filter-hint">状态筛选作用于当前页列表</span>
            <el-button size="small" :loading="listLoading" @click="fetchFlows">刷新</el-button>
          </div>

          <el-alert
            v-if="metricsFailed"
            class="metrics-alert"
            type="info"
            :closable="false"
            show-icon
          >
            <template #title>
              暂无指标，指标服务暂不可用
              <router-link to="/content/metrics" class="inline-link">去数据看板 →</router-link>
            </template>
          </el-alert>

          <el-alert
            v-if="unauthorizedPlatforms.length"
            class="unauth-alert"
            type="warning"
            :closable="false"
            show-icon
          >
            <template #title>
              以下平台尚未授权：{{ unauthorizedPlatforms.map(platformName).join('、') }}，发布可能失败
              <router-link to="/accounts" class="inline-link">去授权 →</router-link>
            </template>
          </el-alert>

          <el-table
            v-loading="listLoading"
            :data="visibleFlows"
            border
            stripe
            size="small"
            empty-text="暂无发布记录"
            style="width: 100%"
          >
            <el-table-column label="标题" min-width="170" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="cell-title">{{ row.title || '（无标题）' }}</span>
              </template>
            </el-table-column>

            <el-table-column label="平台" min-width="170">
              <template #default="{ row }">
                <div class="platform-cell">
                  <el-tag
                    v-for="p in row.platforms || []"
                    :key="p"
                    size="small"
                    effect="plain"
                    class="platform-tag"
                    >{{ platformName(p) }}</el-tag
                  >
                  <el-tag
                    v-if="
                      platformMetaLoaded &&
                      (row.platforms || []).some((p) => !isPlatformAuthorized(p))
                    "
                    size="small"
                    type="danger"
                    effect="plain"
                    >未授权</el-tag
                  >
                </div>
              </template>
            </el-table-column>

            <el-table-column label="状态" width="130">
              <template #default="{ row }">
                <div class="status-cell">
                  <el-tag :type="statusMeta(row.status).type" size="small">{{
                    statusMeta(row.status).label
                  }}</el-tag>
                  <el-tag
                    v-if="auditMeta(row.auditStatus)"
                    :type="auditMeta(row.auditStatus).type"
                    size="small"
                    effect="plain"
                    >{{ auditMeta(row.auditStatus).label }}</el-tag
                  >
                </div>
              </template>
            </el-table-column>

            <el-table-column label="定时发布" width="155">
              <template #default="{ row }">{{ formatTime(row.scheduledAt) }}</template>
            </el-table-column>

            <el-table-column label="曝光" width="90">
              <template #default="{ row }">
                <span v-if="flowMetricsMap[row.id]" class="metric-value">{{
                  formatNumber(flowMetricsMap[row.id].impressions)
                }}</span>
                <span v-else class="metric-muted">暂无指标</span>
              </template>
            </el-table-column>

            <el-table-column label="互动" width="90">
              <template #default="{ row }">
                <span v-if="flowMetricsMap[row.id]" class="metric-value">{{
                  formatNumber(flowMetricsMap[row.id].interactions)
                }}</span>
                <span v-else class="metric-muted">暂无指标</span>
              </template>
            </el-table-column>

            <el-table-column label="ROI" width="80">
              <template #default="{ row }">
                <span v-if="flowMetricsMap[row.id]" class="metric-value">{{
                  formatRoi(flowMetricsMap[row.id].roi)
                }}</span>
                <span v-else class="metric-muted">暂无指标</span>
              </template>
            </el-table-column>

            <el-table-column label="创建时间" width="155">
              <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
            </el-table-column>

            <el-table-column label="操作" width="290" fixed="right">
              <template #default="{ row }">
                <el-button text size="small" @click="handleViewDetail(row)">详情</el-button>
                <el-button
                  v-if="canExecute(row)"
                  text
                  size="small"
                  type="primary"
                  :loading="actionLoadingId === row.id"
                  @click="handleExecute(row)"
                  >{{ lower(row.status) === 'pending' ? '执行' : '重试' }}</el-button
                >
                <el-button
                  v-if="canPause(row)"
                  text
                  size="small"
                  :loading="actionLoadingId === row.id"
                  @click="handlePause(row)"
                  >暂停</el-button
                >
                <el-button
                  v-if="canResume(row)"
                  text
                  size="small"
                  type="success"
                  :loading="actionLoadingId === row.id"
                  @click="handleResume(row)"
                  >恢复</el-button
                >
                <el-button
                  v-if="canReschedule(row)"
                  text
                  size="small"
                  @click="openReschedule(row)"
                  >改期</el-button
                >
                <el-button
                  v-if="canCancel(row)"
                  text
                  size="small"
                  type="danger"
                  :loading="actionLoadingId === row.id"
                  @click="handleCancel(row)"
                  >取消</el-button
                >
              </template>
            </el-table-column>
          </el-table>

          <div v-if="total > 0" class="pagination">
            <el-pagination
              v-model:current-page="page.current"
              v-model:page-size="page.size"
              :total="total"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next"
              @current-change="handlePageChange"
              @size-change="handleSizeChange"
            />
          </div>
        </el-tab-pane>

        <!-- ========== 发布日历 ========== -->
        <el-tab-pane label="发布日历" name="calendar">
          <div class="calendar-toolbar">
            <el-button size="small" @click="shiftMonth(-1)">上一月</el-button>
            <el-date-picker
              v-model="monthValue"
              type="month"
              value-format="YYYY-MM"
              format="YYYY 年 MM 月"
              :clearable="false"
              style="width: 160px"
              @change="loadCalendar"
            />
            <el-button size="small" @click="shiftMonth(1)">下一月</el-button>
            <el-button size="small" :loading="calendarLoading" @click="loadCalendar"
              >刷新</el-button
            >
          </div>

          <div v-loading="calendarLoading" class="calendar-list">
            <el-empty
              v-if="!calendarLoading && calendarGroups.length === 0"
              description="本月暂无定时发布"
            />
            <div v-for="group in calendarGroups" :key="group.date" class="cal-group">
              <div class="cal-date">{{ group.label }}</div>
              <div v-for="ev in group.events" :key="ev.id" class="cal-card">
                <div class="cal-top">
                  <span class="cal-time">{{ formatTime(ev.scheduledAt).slice(11, 16) }}</span>
                  <span class="cal-title">{{ ev.title || '（无标题）' }}</span>
                  <el-tag :type="statusMeta(ev.status).type" size="small">{{
                    statusMeta(ev.status).label
                  }}</el-tag>
                </div>
                <div v-if="ev.platforms && ev.platforms.length" class="cal-platforms">
                  <el-tag
                    v-for="p in ev.platforms"
                    :key="p"
                    size="small"
                    effect="plain"
                    class="platform-tag"
                    >{{ platformName(p) }}</el-tag
                  >
                </div>
                <div v-if="ev.body" class="cal-body">{{ ev.body }}</div>
                <div class="cal-foot">
                  <div class="cal-links">
                    <a
                      v-for="link in ev.sourceLinks || []"
                      :key="link.url"
                      :href="link.url"
                      target="_blank"
                      rel="noopener"
                      class="cal-link"
                      >{{ platformName(link.platform) }}链接</a
                    >
                  </div>
                  <div class="cal-actions">
                    <el-button
                      v-if="canExecute(ev)"
                      text
                      size="small"
                      type="primary"
                      :loading="actionLoadingId === ev.id"
                      @click="handleExecute(ev)"
                      >执行</el-button
                    >
                    <el-button v-if="canReschedule(ev)" text size="small" @click="openReschedule(ev)"
                      >改期</el-button
                    >
                    <el-button
                      v-if="canCancel(ev)"
                      text
                      size="small"
                      type="danger"
                      :loading="actionLoadingId === ev.id"
                      @click="handleCancel(ev)"
                      >取消</el-button
                    >
                  </div>
                </div>
              </div>
            </div>
          </div>
        </el-tab-pane>

        <!-- ========== 平台账号 ========== -->
        <el-tab-pane label="平台账号" name="accounts">
          <div class="accounts-head">
            <span class="accounts-hint">已授权 {{ accounts.length }} 个平台账号</span>
            <div class="accounts-actions">
              <el-button size="small" :loading="accountsLoading" @click="loadAccounts"
                >刷新</el-button
              >
              <el-button size="small" type="primary" @click="router.push('/accounts')"
                >去管理账号</el-button
              >
            </div>
          </div>

          <el-table
            v-loading="accountsLoading"
            :data="accounts"
            border
            stripe
            size="small"
            empty-text="暂无已授权账号"
            style="width: 100%"
          >
            <el-table-column label="平台" min-width="140">
              <template #default="{ row }">{{ platformName(row.platform) }}</template>
            </el-table-column>
            <el-table-column label="账号名称" min-width="160" show-overflow-tooltip>
              <template #default="{ row }">{{ row.accountName || '账号#' + row.id }}</template>
            </el-table-column>
            <el-table-column label="授权状态" width="110">
              <template #default="{ row }">
                <el-tag :type="row.authorized ? 'success' : 'danger'" size="small">{{
                  row.authorized ? '已授权' : '未授权'
                }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">{{ row.status || '-' }}</template>
            </el-table-column>
            <el-table-column label="过期时间" width="170">
              <template #default="{ row }">{{ formatTime(row.expiresAt) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="100">
              <template #default>
                <el-button text size="small" type="primary" @click="router.push('/accounts')"
                  >管理</el-button
                >
              </template>
            </el-table-column>
          </el-table>

          <div class="accounts-tip">未找到账号？前往平台账号页完成授权后再发布。</div>
        </el-tab-pane>
      </el-tabs>
    </div>

    <!-- 发布详情 -->
    <el-dialog
      v-model="detailVisible"
      title="发布详情"
      width="min(680px, 94vw)"
      destroy-on-close
    >
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detailData">
          <div class="detail-row">
            <span class="detail-label">标题：</span>
            <span class="detail-value">{{ detailData.title || '（无标题）' }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-label">状态：</span>
            <el-tag :type="statusMeta(detailData.status).type" size="small">{{
              statusMeta(detailData.status).label
            }}</el-tag>
            <el-tag
              v-if="auditMeta(detailData.auditStatus)"
              :type="auditMeta(detailData.auditStatus).type"
              size="small"
              effect="plain"
              >{{ auditMeta(detailData.auditStatus).label }}</el-tag
            >
            <span v-if="detailData.scheduledAt" class="detail-extra">
              定时：{{ formatTime(detailData.scheduledAt) }}
            </span>
          </div>
          <div v-if="detailData.attemptCount != null" class="detail-row">
            <span class="detail-label">尝试次数：</span>
            <span class="detail-value">{{ detailData.attemptCount }} 次</span>
          </div>
          <div v-if="detailData.lastError" class="detail-row">
            <span class="detail-label">最近错误：</span>
            <span class="detail-error">{{ detailData.lastError }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-label">创建时间：</span>
            <span class="detail-value">{{ formatTime(detailData.createdAt) }}</span>
          </div>
          <div class="detail-records">
            <div class="detail-records-title">各平台发布结果</div>
            <el-table :data="detailData.records || []" border size="small" style="width: 100%">
              <el-table-column label="平台" min-width="110">
                <template #default="{ row }">{{ platformName(row.platform) }}</template>
              </el-table-column>
              <el-table-column label="状态" width="90">
                <template #default="{ row }">
                  <el-tag :type="recordStatusMeta(row.status).type" size="small">{{
                    recordStatusMeta(row.status).label
                  }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="链接" min-width="140">
                <template #default="{ row }">
                  <a
                    v-if="row.postUrl"
                    :href="row.postUrl"
                    target="_blank"
                    rel="noopener"
                    class="detail-link"
                    >查看帖子</a
                  >
                  <span v-else class="detail-muted">-</span>
                </template>
              </el-table-column>
              <el-table-column label="错误" min-width="160" show-overflow-tooltip>
                <template #default="{ row }">
                  <span v-if="row.error" class="detail-error">{{ row.error }}</span>
                  <span v-else class="detail-muted">-</span>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </template>
        <el-empty v-else-if="!detailLoading" description="暂无数据" />
      </div>
    </el-dialog>

    <!-- 改期 -->
    <el-dialog v-model="rescheduleVisible" title="发布改期" width="min(420px, 94vw)">
      <div class="reschedule-body">
        <p class="reschedule-tip">仅待发布、暂停或失败的发布流可改期，发布时间需晚于当前时间。</p>
        <el-date-picker
          v-model="rescheduleForm.scheduledAt"
          type="datetime"
          placeholder="选择新的发布时间"
          format="YYYY-MM-DD HH:mm"
          value-format="YYYY-MM-DDTHH:mm:ss"
          :disabled-date="disablePastDate"
          style="width: 100%"
        />
      </div>
      <template #footer>
        <el-button @click="rescheduleVisible = false">取消</el-button>
        <el-button type="primary" @click="submitReschedule">确认改期</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.publish-center {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 6vw, 80px) 80px;
}

.page-inner {
  max-width: 1200px;
  margin: 0 auto;
}

.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 20px;
}

.page-title {
  margin: 0 0 6px;
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text);
  font-family: var(--ds-font-display, 'Fraunces', 'Noto Serif SC', serif);
}

.page-sub {
  margin: 0;
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.new-btn {
  border-radius: 8px;
  font-weight: 600;
}

.publish-tabs :deep(.el-tabs__header) {
  margin-bottom: 18px;
}

.filter-bar,
.calendar-toolbar,
.accounts-head {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.filter-hint {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.metrics-alert,
.unauth-alert {
  margin-bottom: 12px;
  border-radius: 8px;
}

.inline-link {
  margin-left: 6px;
  font-weight: 600;
  color: var(--ds-primary-dark, #b89042);
}

.cell-title {
  color: var(--ds-text);
  font-weight: 500;
}

.platform-cell,
.status-cell {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  align-items: center;
}

.platform-tag {
  background: rgba(212, 168, 87, 0.08) !important;
  border-color: rgba(212, 168, 87, 0.3) !important;
  color: var(--ds-primary-dark, #b89042) !important;
}

.metric-value {
  font-weight: 600;
  color: var(--ds-text);
}

.metric-muted {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 20px;
}

/* ---------- 日历 ---------- */
.calendar-list {
  min-height: 180px;
}

.cal-group {
  margin-bottom: 20px;
}

.cal-date {
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-text-secondary);
  margin-bottom: 10px;
  padding-left: 2px;
}

.cal-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  padding: 14px 16px;
  margin-bottom: 10px;
  transition: all 0.2s ease;
}

.cal-card:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow-hover);
}

.cal-top {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 8px;
}

.cal-time {
  font-family: var(--ds-font-mono, monospace);
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-primary-dark, #b89042);
}

.cal-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cal-platforms {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  margin-bottom: 6px;
}

.cal-body {
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  margin-bottom: 8px;
}

.cal-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.cal-links {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}

.cal-link {
  font-size: 12px;
  color: var(--ds-primary);
  text-decoration: none;
}

.cal-link:hover {
  text-decoration: underline;
}

.cal-actions {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 4px;
}

/* ---------- 平台账号 ---------- */
.accounts-hint {
  font-size: 13px;
  color: var(--ds-text-secondary);
}

.accounts-actions {
  margin-left: auto;
  display: flex;
  gap: 8px;
}

.accounts-tip {
  margin-top: 12px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

/* ---------- 详情 / 改期 ---------- */
.detail-body {
  min-height: 120px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.detail-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  flex-wrap: wrap;
}

.detail-label {
  color: var(--ds-text-tertiary);
  min-width: 84px;
}

.detail-value {
  color: var(--ds-text);
  font-weight: 500;
}

.detail-extra {
  margin-left: 8px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.detail-records-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text-secondary);
  margin-bottom: 10px;
}

.detail-link {
  color: var(--ds-primary-dark, #b89042);
  font-size: 13px;
  text-decoration: none;
}

.detail-link:hover {
  text-decoration: underline;
}

.detail-error {
  color: #f5576c;
  font-size: 12px;
}

.detail-muted {
  color: var(--ds-text-tertiary);
}

.reschedule-tip {
  margin: 0 0 14px;
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
}

@media (max-width: 640px) {
  .publish-center {
    padding: 20px 16px 60px;
  }
  .page-title {
    font-size: 20px;
  }
  .filter-bar,
  .calendar-toolbar,
  .accounts-head {
    gap: 8px;
  }
  .accounts-actions {
    margin-left: 0;
  }
}
</style>
