<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Promotion, Clock, VideoPlay, Loading } from '@element-plus/icons-vue'
import { listPlatforms, listAccounts } from '../../api/account'
import {
  createPublish,
  listPublishes,
  getPublishStatus,
  executePublish,
  cancelPublish,
  pausePublish,
  resumePublish,
  copyPublish
} from '../../api/publish'
import { estimatePointsByFeature } from '../../api/points'
import { getPoints } from '../../api/generate'
import { track } from '../../utils/track'
import PointsEstimate from '../../components/PointsEstimate.vue'

/* ============================================================
 * 多平台一键发布面板
 * - 嵌入 Generate.vue 底部，可接收生成结果作为 props 自动填充
 * - 14 平台 checkbox-button：已授权高亮，未授权灰色 + 「未授权」标签
 * - 立即发布 / 定时发布（el-date-picker）
 * - 最近 5 条发布任务表格
 * ========================================================== */

const router = useRouter()

const props = defineProps({
  // 生成结果（可选，由 Generate.vue 传入）
  title: { type: String, default: '' },
  body: { type: String, default: '' },
  mediaUrls: { type: Array, default: () => [] },
  // 本次内容对应的生成任务ID，用于发布归因
  genTaskId: { type: [Number, String], default: null }
})

/* ---------- 平台元数据 + 授权状态 ---------- */
const platformMetaList = ref([]) // listPlatforms() 返回：platformCode / name / icon / authorized / status
const authorizedPlatforms = ref([]) // 已授权 platformCode 列表
const accounts = ref([]) // listAccounts() 返回：id / platform / accountName / authorized / status

/* ---------- 表单 ---------- */
const form = reactive({
  selectedPlatforms: [],
  publishMode: 'immediate', // immediate / scheduled
  scheduledAt: null,
  platformAccounts: {}, // platform -> accountId（可选，缺省用平台默认账号）
  title: '',
  body: ''
})

const submitting = ref(false)
const tableLoading = ref(false)
const recentList = ref([])
const detailVisible = ref(false)
const detailLoading = ref(false)
const detailData = ref(null)
const points = ref(null)
const featureCost = ref(0)
const featureEnabled = ref(true)

const fetchPoints = async () => {
  try {
    points.value = await getPoints()
  } catch (e) {}
}

const fetchFeatureCost = async () => {
  try {
    const res = await estimatePointsByFeature('marketing:publish')
    featureCost.value = res?.cost || 0
    featureEnabled.value = res?.enabled !== false && res?.hasPermission !== false
  } catch (e) {
    featureCost.value = 0
    featureEnabled.value = false
  }
}

/* ---------- 计算属性 ---------- */
const platformDisplayList = computed(() => {
  // 保持平台注册顺序（listPlatforms 已按 PlatformConfig 注册顺序返回）
  return platformMetaList.value.map((p) => ({
    platformCode: p.platformCode,
    name: p.name || p.platformCode,
    icon: p.icon,
    authorized: !!p.authorized,
    status: p.status
  }))
})

const authorizedCount = computed(() => platformDisplayList.value.filter((p) => p.authorized).length)
// 按平台分组的已授权账号（用于发布时选择具体账号）
const accountsByPlatform = computed(() => {
  const map = {}
  for (const a of accounts.value) {
    if (!a || !a.platform) continue
    if (!map[a.platform]) map[a.platform] = []
    map[a.platform].push(a)
  }
  return map
})
const hasSelectedAuthorized = computed(() =>
  form.selectedPlatforms.some((p) => authorizedPlatforms.value.includes(p))
)
// 定时发布时间必须晚于当前时间
const scheduledValid = computed(() => {
  if (form.publishMode !== 'scheduled') return true
  if (!form.scheduledAt) return false
  return new Date(form.scheduledAt).getTime() > Date.now()
})
const canSubmit = computed(
  () =>
    featureEnabled.value &&
    form.selectedPlatforms.length > 0 &&
    (form.publishMode === 'immediate' || (form.publishMode === 'scheduled' && scheduledValid.value)) &&
    !submitting.value
)

// 只允许选择今天及以后的日期，具体时分在提交时校验
const disablePastDate = (d) => {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return d.getTime() < today.getTime()
}

/* ---------- 监听 props 变化（生成结果回填） ---------- */
watch(
  () => [props.title, props.body, props.mediaUrls],
  () => {
    if (props.title) form.title = props.title
    if (props.body) form.body = props.body
  },
  { immediate: true }
)

/* ---------- 数据加载 ---------- */
const fetchPlatformMeta = async () => {
  try {
    const data = await listPlatforms()
    platformMetaList.value = data || []
    authorizedPlatforms.value = platformMetaList.value
      .filter((p) => p.authorized)
      .map((p) => p.platformCode)
  } catch (e) {
    platformMetaList.value = []
    authorizedPlatforms.value = []
  }
}

const fetchAccounts = async () => {
  try {
    const data = await listAccounts()
    accounts.value = data || []
  } catch (e) {
    accounts.value = []
  }
}

const fetchRecent = async () => {
  tableLoading.value = true
  try {
    const data = await listPublishes({ page: 1, size: 5 })
    recentList.value = (data && data.records) || []
  } catch (e) {
    recentList.value = []
  } finally {
    tableLoading.value = false
  }
}

/* ---------- 平台 checkbox 是否禁用（未授权仅置灰不禁止选择，允许用户先选后去授权） ---------- */
const isPlatformAuthorized = (code) => authorizedPlatforms.value.includes(code)

// 仅收集已选平台且已选择账号的映射，缺省不传（后端用平台默认账号）
const buildSelectedPlatformAccounts = () => {
  const map = {}
  for (const p of form.selectedPlatforms) {
    const accId = form.platformAccounts[p]
    if (accId) map[p] = Number(accId)
  }
  return Object.keys(map).length ? map : undefined
}

/* ---------- 提交发布 ---------- */
const handleSubmit = async () => {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (!form.selectedPlatforms.length) {
    ElMessage.warning('请至少选择一个目标平台')
    return
  }
  // 选中未授权平台时给出提示但不阻断（用户可前往「平台账号」授权后再触发）
  const unauthorizedSelected = form.selectedPlatforms.filter((p) => !isPlatformAuthorized(p))
  if (unauthorizedSelected.length) {
    const names = unauthorizedSelected
      .map((c) => platformDisplayList.value.find((p) => p.platformCode === c)?.name || c)
      .join('、')
    try {
      await ElMessageBox.confirm(
        `以下平台尚未授权：${names}。未授权平台的发布会失败，是否继续？`,
        '平台授权提醒',
        { confirmButtonText: '继续发布', cancelButtonText: '取消', type: 'warning' }
      )
    } catch (e) {
      return
    }
  }
  if (form.publishMode === 'scheduled' && !form.scheduledAt) {
    ElMessage.warning('请选择定时发布时间')
    return
  }
  if (form.publishMode === 'scheduled' && !scheduledValid.value) {
    ElMessage.warning('定时发布时间必须晚于当前时间')
    return
  }

  const payload = {
    title: form.title || undefined,
    body: form.body || undefined,
    mediaUrls: props.mediaUrls && props.mediaUrls.length ? props.mediaUrls : undefined,
    platforms: form.selectedPlatforms.slice(),
    platformAccounts: buildSelectedPlatformAccounts(),
    scheduledAt: form.publishMode === 'scheduled' ? form.scheduledAt : undefined,
    genTaskId: props.genTaskId ? Number(props.genTaskId) : undefined
  }

  submitting.value = true
  try {
    const flowId = await createPublish(payload)
    track('publish_submit', {
      platformCount: form.selectedPlatforms.length,
      mode: form.publishMode,
      taskId: props.genTaskId ? Number(props.genTaskId) : null
    })
    ElMessage.success(form.publishMode === 'scheduled' ? '定时发布任务已创建' : '发布请求已提交')
    // 重置部分表单
    form.selectedPlatforms = []
    form.platformAccounts = {}
    form.publishMode = 'immediate'
    form.scheduledAt = null
    await fetchRecent()
    // 发布成功扣除积分，刷新余额
    await fetchPoints()
    // 异步刷新一次状态（AiToEarn 可能异步处理）
    if (flowId) {
      setTimeout(() => refreshStatusSilently(flowId), 3000)
    }
  } catch (e) {
    // request.js 已统一提示
  } finally {
    submitting.value = false
  }
}

const refreshStatusSilently = async (flowId) => {
  try {
    await getPublishStatus(flowId)
    await fetchRecent()
  } catch (e) {
    // 静默刷新
  }
}

/* ---------- 查看详情 ---------- */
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

/* ---------- 手动触发执行（定时到期后） ---------- */
const handleExecute = async (row) => {
  try {
    await ElMessageBox.confirm('确认立即触发该发布流的实际发布？', '触发发布', {
      confirmButtonText: '立即执行',
      cancelButtonText: '取消',
      type: 'info'
    })
    await executePublish(row.id)
    ElMessage.success('已触发执行')
    await fetchRecent()
  } catch (e) {
    // 取消或失败
  }
}

/* ---------- 暂停 / 恢复 / 取消 / 复制 ---------- */
const handlePause = async (row) => {
  try {
    await pausePublish(row.id)
    ElMessage.success('已暂停')
    await fetchRecent()
  } catch (e) {
    /* 已统一提示 */
  }
}
const handleResume = async (row) => {
  try {
    await resumePublish(row.id)
    ElMessage.success('已恢复')
    await fetchRecent()
  } catch (e) {
    /* 已统一提示 */
  }
}
const handleCancel = async (row) => {
  try {
    await ElMessageBox.confirm('确认取消该发布流？取消后不可恢复。', '取消发布', {
      confirmButtonText: '确认取消',
      cancelButtonText: '再想想',
      type: 'warning'
    })
    await cancelPublish(row.id)
    ElMessage.success('已取消')
    await fetchRecent()
  } catch (e) {
    /* 取消或失败 */
  }
}
const handleCopy = async (row) => {
  try {
    await copyPublish(row.id)
    ElMessage.success('已复制为新的发布流')
    await fetchRecent()
  } catch (e) {
    /* 已统一提示 */
  }
}

/* ---------- 状态样式映射 ---------- */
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

const formatTime = (t) => {
  if (!t) return '-'
  return String(t).replace('T', ' ').slice(0, 19)
}

const platformNames = (codes) => {
  if (!codes || !codes.length) return '-'
  return codes
    .map((c) => platformDisplayList.value.find((p) => p.platformCode === c)?.name || c)
    .join('、')
}

onMounted(() => {
  fetchPlatformMeta()
  fetchAccounts()
  fetchRecent()
  fetchPoints()
  fetchFeatureCost()
})
</script>

<template>
  <div v-loading="submitting" class="publish-panel">
    <div class="panel-header">
      <div class="panel-title-wrap">
        <el-icon class="panel-icon"><Promotion /></el-icon>
        <h3 class="panel-title">多平台一键发布</h3>
      </div>
      <p class="panel-subtitle">
        选择已授权平台，将上方生成的内容一键分发到多个社交平台
        <span class="auth-count"
          >已授权 {{ authorizedCount }} / {{ platformDisplayList.length }} 个平台</span
        >
      </p>
    </div>

    <div class="panel-body">
      <!-- 标题 -->
      <div class="form-block">
        <label class="block-label">发布标题</label>
        <el-input
          v-model="form.title"
          placeholder="选填，留空则使用平台默认标题"
          clearable
          maxlength="120"
          show-word-limit
        />
      </div>

      <!-- 正文（仅展示，不强制编辑；正文过长会在服务端按平台限制自动截断） -->
      <div class="form-block">
        <label class="block-label">
          正文
          <span class="block-hint">（已自动填充上方生成结果，过长将按各平台限制自动截断）</span>
        </label>
        <el-input
          v-model="form.body"
          type="textarea"
          :rows="3"
          placeholder="选填，正文内容"
          maxlength="5000"
        />
      </div>

      <!-- 平台选择 -->
      <div class="form-block">
        <label class="block-label">
          目标平台
          <span class="block-hint">已选择 {{ form.selectedPlatforms.length }} 个</span>
        </label>
        <el-checkbox-group v-model="form.selectedPlatforms" class="platform-checkbox-group">
          <el-checkbox-button
            v-for="p in platformDisplayList"
            :key="p.platformCode"
            :label="p.platformCode"
            :class="[
              'platform-cb',
              { 'is-authorized': p.authorized, 'is-unauthorized': !p.authorized }
            ]"
          >
            <span class="platform-cb-name">{{ p.name }}</span>
            <span v-if="!p.authorized" class="platform-cb-tag">未授权</span>
            <span v-else class="platform-cb-tag tag-ok">已授权</span>
          </el-checkbox-button>
        </el-checkbox-group>
      </div>

      <!-- 发布账号选择（可选，缺省用平台默认账号） -->
      <div
        v-if="
          form.selectedPlatforms.some((p) => accountsByPlatform[p] && accountsByPlatform[p].length)
        "
        class="form-block"
      >
        <label class="block-label">发布账号（可选）</label>
        <div style="display: flex; flex-wrap: wrap; gap: 12px; align-items: center">
          <template v-for="p in form.selectedPlatforms" :key="p">
            <div
              v-if="accountsByPlatform[p] && accountsByPlatform[p].length"
              style="display: flex; align-items: center; gap: 6px"
            >
              <span style="font-size: 12px; color: #606266">{{
                platformDisplayList.find((x) => x.platformCode === p)?.name || p
              }}</span>
              <el-select
                v-model="form.platformAccounts[p]"
                placeholder="默认账号"
                size="small"
                style="width: 170px"
                clearable
              >
                <el-option
                  v-for="a in accountsByPlatform[p]"
                  :key="a.id"
                  :label="a.accountName || '账号#' + a.id"
                  :value="a.id"
                />
              </el-select>
            </div>
          </template>
        </div>
      </div>

      <!-- 发布方式 -->
      <div class="form-block">
        <label class="block-label">发布方式</label>
        <el-radio-group v-model="form.publishMode" class="mode-radio">
          <el-radio-button label="immediate">立即发布</el-radio-button>
          <el-radio-button label="scheduled">定时发布</el-radio-button>
        </el-radio-group>
        <div v-if="form.publishMode === 'scheduled'" class="scheduled-picker">
          <el-date-picker
            v-model="form.scheduledAt"
            type="datetime"
            placeholder="选择定时发布时间"
            format="YYYY-MM-DD HH:mm"
            value-format="YYYY-MM-DDTHH:mm:ss"
            :disabled-date="disablePastDate"
            style="width: 280px"
          />
          <el-icon class="picker-icon"><Clock /></el-icon>
          <span v-if="form.scheduledAt && !scheduledValid" class="scheduled-warn"
            >发布时间需晚于当前时间</span
          >
        </div>
      </div>

      <!-- 媒体提示 -->
      <div v-if="mediaUrls && mediaUrls.length" class="media-tip">
        <el-icon><VideoPlay /></el-icon>
        <span>已附带 {{ mediaUrls.length }} 个媒体资源，将随正文一起分发</span>
      </div>

      <PointsEstimate
        :balance="points ?? 0"
        :cost="featureCost"
        :enabled="featureEnabled"
        feature-label="内容发布"
      />

      <!-- 操作按钮 -->
      <div class="action-bar">
        <el-button
          type="primary"
          class="publish-btn"
          :disabled="!canSubmit"
          :loading="submitting"
          @click="handleSubmit"
        >
          <el-icon v-if="!submitting"><Promotion /></el-icon>
          {{
            submitting
              ? '发布中...'
              : form.publishMode === 'scheduled'
                ? '创建定时任务'
                : '立即发布'
          }}
        </el-button>
        <span v-if="!hasSelectedAuthorized && form.selectedPlatforms.length" class="warn-text">
          所选平台均未授权，发布将失败
        </span>
      </div>
    </div>

    <!-- 最近任务表格 -->
    <div class="recent-section">
      <div class="recent-header">
        <h4 class="recent-title">最近发布任务</h4>
        <div class="recent-actions">
          <el-button text size="small" @click="router.push('/publish')">查看全部发布 →</el-button>
          <el-button text size="small" @click="fetchRecent">刷新</el-button>
        </div>
      </div>
      <el-table
        v-loading="tableLoading"
        :data="recentList"
        border
        stripe
        size="small"
        empty-text="暂无发布任务"
        style="width: 100%"
      >
        <el-table-column label="标题" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="cell-title">{{ row.title || '（无标题）' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="平台" min-width="160">
          <template #default="{ row }">
            <div class="platform-cell">
              <el-tag
                v-for="p in (row.platforms || []).slice(0, 3)"
                :key="p"
                size="small"
                effect="plain"
                class="platform-tag"
                >{{ platformDisplayList.find((x) => x.platformCode === p)?.name || p }}</el-tag
              >
              <span v-if="(row.platforms || []).length > 3" class="more-tag"
                >+{{ row.platforms.length - 3 }}</span
              >
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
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
        <el-table-column label="创建时间" width="160">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="300" fixed="right">
          <template #default="{ row }">
            <el-button text size="small" @click="handleViewDetail(row)">详情</el-button>
            <el-button
              v-if="
                row.status === 'pending' ||
                row.status === 'failed' ||
                row.status === 'partial_success'
              "
              text
              size="small"
              type="primary"
              @click="handleExecute(row)"
              >{{ row.status === 'pending' ? '执行' : '重试' }}</el-button
            >
            <el-button v-if="row.status === 'pending'" text size="small" @click="handlePause(row)"
              >暂停</el-button
            >
            <el-button
              v-if="row.status === 'paused'"
              text
              size="small"
              type="success"
              @click="handleResume(row)"
              >恢复</el-button
            >
            <el-button
              v-if="row.status === 'pending' || row.status === 'paused'"
              text
              size="small"
              type="danger"
              @click="handleCancel(row)"
              >取消</el-button
            >
            <el-button v-if="row.status !== 'cancelled'" text size="small" @click="handleCopy(row)"
              >复制</el-button
            >
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 详情弹窗 -->
    <el-dialog v-model="detailVisible" title="发布详情" width="min(640px, 94vw)" class="resizable-dialog" destroy-on-close>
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
              <el-table-column label="平台" min-width="120">
                <template #default="{ row }">
                  {{
                    platformDisplayList.find((x) => x.platformCode === row.platform)?.name ||
                    row.platform
                  }}
                </template>
              </el-table-column>
              <el-table-column label="状态" width="90">
                <template #default="{ row }">
                  <el-tag :type="recordStatusMeta(row.status).type" size="small">{{
                    recordStatusMeta(row.status).label
                  }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="链接" min-width="160">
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
              <el-table-column label="错误" min-width="180" show-overflow-tooltip>
                <template #default="{ row }">
                  <span v-if="row.error" class="detail-error">{{ row.error }}</span>
                  <span v-else class="detail-muted">-</span>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </template>
        <div v-else-if="!detailLoading" class="detail-empty">暂无数据</div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.publish-panel {
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border, #ebe5d6);
  border-radius: var(--ds-radius-lg, 20px);
  padding: 24px 28px;
  box-shadow: var(
    --ds-shadow,
    0 1px 2px rgba(26, 24, 20, 0.04),
    0 8px 24px -12px rgba(26, 24, 20, 0.12)
  );
  margin-top: 8px;
}

.panel-header {
  margin-bottom: 20px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--ds-border, #ebe5d6);
}

.panel-title-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}

.panel-icon {
  font-size: 20px;
  color: var(--ds-primary, #d4a857);
}

.panel-title {
  margin: 0;
  font-size: 18px;
  font-weight: 700;
  color: var(--ds-text, #1a1814);
  font-family: var(--ds-font-display, 'Fraunces', 'Noto Serif SC', serif);
  letter-spacing: -0.01em;
}

.panel-subtitle {
  margin: 0;
  font-size: 13px;
  color: var(--ds-text-tertiary, #9a9483);
  line-height: 1.6;
}

.auth-count {
  margin-left: 8px;
  padding: 2px 8px;
  background: rgba(212, 168, 87, 0.12);
  color: var(--ds-primary-dark, #b89042);
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
}

.panel-body {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.form-block {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.block-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary, #5c5648);
  display: flex;
  align-items: center;
  gap: 6px;
}

.block-hint {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9a9483);
  font-weight: 400;
}

/* 平台 checkbox */
.platform-checkbox-group {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.platform-cb {
  position: relative;
  border-radius: 10px !important;
  border: 1.5px solid var(--ds-border, #ebe5d6) !important;
  background: #fff !important;
  padding: 8px 14px !important;
  transition: var(--ds-transition, all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1));
  overflow: hidden;
}

.platform-cb :deep(.el-checkbox-button__inner) {
  border: none !important;
  box-shadow: none !important;
  padding: 0 !important;
  background: transparent !important;
  color: var(--ds-text-secondary, #5c5648) !important;
  font-weight: 500;
  font-size: 13px;
  line-height: 1.4;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.platform-cb.is-authorized {
  border-color: rgba(212, 168, 87, 0.45) !important;
  background: linear-gradient(
    135deg,
    rgba(212, 168, 87, 0.06),
    rgba(212, 168, 87, 0.02)
  ) !important;
}

.platform-cb.is-authorized :deep(.el-checkbox-button__inner) {
  color: var(--ds-text, #1a1814) !important;
  font-weight: 600;
}

.platform-cb.is-unauthorized {
  opacity: 0.65;
  background: var(--ds-bg-page, #f5f0e2) !important;
}

.platform-cb.is-unauthorized :deep(.el-checkbox-button__inner) {
  color: var(--ds-text-tertiary, #9a9483) !important;
}

/* 选中态 */
.platform-cb.is-checked,
.platform-cb:has(.el-checkbox-button__original:checked) {
  border-color: var(--ds-primary, #d4a857) !important;
  border-width: 2px !important;
  background: linear-gradient(
    135deg,
    rgba(212, 168, 87, 0.18),
    rgba(212, 168, 87, 0.06)
  ) !important;
  box-shadow: 0 4px 12px rgba(212, 168, 87, 0.22);
}

.platform-cb.is-checked :deep(.el-checkbox-button__inner),
.platform-cb:has(.el-checkbox-button__original:checked) :deep(.el-checkbox-button__inner) {
  color: var(--ds-primary-dark, #b89042) !important;
  font-weight: 700;
}

.platform-cb-name {
  display: inline-block;
}

.platform-cb-tag {
  display: inline-block;
  margin-left: 4px;
  padding: 1px 6px;
  font-size: 10px;
  border-radius: 4px;
  background: var(--ds-bg-page, #f5f0e2);
  color: var(--ds-text-tertiary, #9a9483);
  font-weight: 500;
}

.platform-cb-tag.tag-ok {
  background: rgba(212, 168, 87, 0.18);
  color: var(--ds-primary-dark, #b89042);
}

/* 发布方式 */
.mode-radio {
  display: flex;
  gap: 0;
}

.scheduled-picker {
  margin-top: 8px;
  position: relative;
  display: inline-flex;
  align-items: center;
}

.picker-icon {
  position: absolute;
  right: 10px;
  color: var(--ds-primary, #d4a857);
  pointer-events: none;
}

.scheduled-warn {
  margin-left: 10px;
  font-size: 12px;
  color: #f5576c;
}

.media-tip {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 12px;
  background: rgba(212, 168, 87, 0.08);
  border: 1px dashed rgba(212, 168, 87, 0.4);
  border-radius: 10px;
  font-size: 12px;
  color: var(--ds-primary-dark, #b89042);
}

/* 操作区 */
.action-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-top: 4px;
}

.publish-btn {
  min-width: 180px;
  height: 44px;
  font-size: 14px;
  font-weight: 600;
  border: none !important;
  border-radius: 12px !important;
  background: linear-gradient(
    135deg,
    var(--ds-primary, #d4a857),
    var(--ds-primary-dark, #b89042)
  ) !important;
  color: #fff !important;
  box-shadow: 0 4px 14px rgba(212, 168, 87, 0.32);
  transition: var(--ds-transition, all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1));
}

.publish-btn:hover:not(:disabled) {
  filter: brightness(1.05);
  transform: translateY(-1px);
  box-shadow: 0 6px 20px rgba(212, 168, 87, 0.42);
}

.publish-btn:disabled {
  background: var(--ds-bg-page, #f5f0e2) !important;
  color: var(--ds-text-tertiary, #9a9483) !important;
  box-shadow: none;
  cursor: not-allowed;
}

.warn-text {
  font-size: 12px;
  color: #f5576c;
}

/* 最近任务 */
.recent-section {
  margin-top: 24px;
  padding-top: 20px;
  border-top: 1px dashed var(--ds-border, #ebe5d6);
}

.recent-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.recent-title {
  margin: 0;
  font-size: 15px;
  font-weight: 700;
  color: var(--ds-text, #1a1814);
  font-family: var(--ds-font-display, 'Fraunces', 'Noto Serif SC', serif);
}

.recent-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.cell-title {
  color: var(--ds-text, #1a1814);
  font-weight: 500;
}

.status-cell {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.platform-cell {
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

.more-tag {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9a9483);
}

/* 详情弹窗 */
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
}

.detail-label {
  color: var(--ds-text-tertiary, #9a9483);
  min-width: 80px;
}

.detail-value {
  color: var(--ds-text, #1a1814);
  font-weight: 500;
}

.detail-extra {
  margin-left: 12px;
  font-size: 12px;
  color: var(--ds-text-tertiary, #9a9483);
}

.detail-records {
  margin-top: 8px;
}

.detail-records-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text-secondary, #5c5648);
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
  color: var(--ds-text-tertiary, #9a9483);
}

.detail-empty {
  padding: 32px;
  text-align: center;
  color: var(--ds-text-tertiary, #9a9483);
  font-size: 13px;
}

@media (max-width: 640px) {
  .publish-panel {
    padding: 18px 16px;
  }
  .publish-btn {
    min-width: 140px;
  }
}
</style>
