<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PaginationBar from '../../components/PaginationBar.vue'
import {
  getMyCreatedTasks,
  cancelTaskMarketTask,
  getTaskMarketDetail,
  getTaskAccepts,
  approveTaskAccept,
  rejectTaskAccept,
  settleTaskAccept
} from '../../api/taskMarket'

const router = useRouter()

const platformOptions = [
  { value: 'douyin', label: '抖音' },
  { value: 'xiaohongshu', label: '小红书' },
  { value: 'wechat', label: '微信视频号' },
  { value: 'wechat_mp', label: '公众号' },
  { value: 'bilibili', label: '哔哩哔哩' },
  { value: 'kuaishou', label: '快手' },
  { value: 'weibo', label: '微博' }
]

const statusMap = {
  open: { text: '可接取', type: 'success' },
  in_progress: { text: '进行中', type: 'warning' },
  completed: { text: '已完成', type: 'info' },
  cancelled: { text: '已取消', type: 'danger' }
}

const loading = ref(false)
// 区分接口错误与空数据
const loadError = ref('')
const list = ref([])
const total = ref(0)
const cancelling = ref(false)

const query = reactive({ page: 1, size: 10 })

const SETTLEMENT_LABELS = {
  CPS: 'CPS 按成交单数',
  CPE: 'CPE 按互动量',
  CPM: 'CPM 按千次曝光'
}

function settlementLabel(code) {
  return SETTLEMENT_LABELS[code] || code || '-'
}

// 结算收益按 1 元 = 1 积分发放
function earningsPoints(row) {
  return Math.round(Number(row.earnings || 0))
}

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

// 接取记录（发布方审核/结算）
const acceptStatusMap = {
  pending: { text: '待提交', type: 'info' },
  submitted: { text: '待审核', type: 'warning' },
  approved: { text: '已通过', type: 'success' },
  rejected: { text: '已驳回', type: 'danger' },
  settled: { text: '已结算', type: 'success' },
  cancelled: { text: '已取消', type: 'info' }
}
const acceptsVisible = ref(false)
const acceptsLoading = ref(false)
const acceptsList = ref([])
const acceptsTotal = ref(0)
const acceptsQuery = reactive({ page: 1, size: 10 })
const currentTask = ref(null)
const actionLoading = ref('')

const approveVisible = ref(false)
const approveForm = reactive({ acceptId: null, engagementCount: 0 })

async function fetchList() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await getMyCreatedTasks({ page: query.page, size: query.size })
    list.value = (res && res.records) || []
    total.value = (res && res.total) || 0
  } catch (e) {
    list.value = []
    total.value = 0
    loadError.value = e?.message || '加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function onPageChange({ page, size }) {
  query.page = page
  query.size = size
  fetchList()
}

function formatTime(val) {
  if (!val) return '-'
  if (Array.isArray(val)) {
    const [y, m, d, h = 0, mi = 0] = val
    const pad = (n) => String(n).padStart(2, '0')
    return `${y}-${pad(m)}-${pad(d)} ${pad(h)}:${pad(mi)}`
  }
  return String(val).replace('T', ' ').slice(0, 16)
}

function platformLabel(code) {
  const o = platformOptions.find((p) => p.value === code)
  return o ? o.label : code || '-'
}

async function viewDetail(row) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getTaskMarketDetail(row.id)
  } catch (e) {
    detail.value = row
  } finally {
    detailLoading.value = false
  }
}

async function openAccepts(row) {
  currentTask.value = row
  acceptsVisible.value = true
  acceptsQuery.page = 1
  await fetchAccepts()
}

async function fetchAccepts() {
  if (!currentTask.value) return
  acceptsLoading.value = true
  try {
    const res = await getTaskAccepts(currentTask.value.id, {
      page: acceptsQuery.page,
      size: acceptsQuery.size
    })
    acceptsList.value = (res && res.records) || []
    acceptsTotal.value = (res && res.total) || 0
  } catch (e) {
    acceptsList.value = []
    acceptsTotal.value = 0
  } finally {
    acceptsLoading.value = false
  }
}

function onAcceptsPageChange() {
  fetchAccepts()
}

function openApprove(row) {
  approveForm.acceptId = row.id
  approveForm.engagementCount = row.engagementCount || 0
  approveVisible.value = true
}

async function confirmApprove() {
  actionLoading.value = 'approve-' + approveForm.acceptId
  try {
    await approveTaskAccept(approveForm.acceptId, Number(approveForm.engagementCount) || 0)
    ElMessage.success('已审核通过，可继续结算')
    approveVisible.value = false
    fetchAccepts()
  } catch (e) {
    /* ignore */
  } finally {
    actionLoading.value = ''
  }
}

async function onReject(row) {
  let reason
  try {
    const result = await ElMessageBox.prompt('请填写驳回原因，接取人可修改后重新提交', '驳回接取记录', {
      confirmButtonText: '确认驳回',
      cancelButtonText: '取消',
      inputPlaceholder: '例如：内容链接无法访问 / 内容与任务要求不符',
      inputValidator: (value) => (value && value.trim() ? true : '驳回原因不能为空'),
      type: 'warning'
    })
    reason = result.value
  } catch (e) {
    return
  }
  actionLoading.value = 'reject-' + row.id
  try {
    await rejectTaskAccept(row.id, reason.trim())
    ElMessage.success('已驳回')
    fetchAccepts()
  } catch (e) {
    /* ignore */
  } finally {
    actionLoading.value = ''
  }
}

async function onSettle(row) {
  try {
    await ElMessageBox.confirm(
      `确认向「${row.userName || '接取人'}」结算 ${earningsPoints(row)} 积分（约 ¥${row.earnings ?? '0.00'}）？积分将从任务冻结预算中扣减，结算后不可撤销`,
      '结算确认',
      {
        confirmButtonText: '确认结算',
        cancelButtonText: '再想想',
        type: 'warning'
      }
    )
  } catch (e) {
    return
  }
  actionLoading.value = 'settle-' + row.id
  try {
    await settleTaskAccept(row.id)
    ElMessage.success('结算完成，收益积分已发放到接取人账户')
    fetchAccepts()
    fetchList()
  } catch (e) {
    /* ignore */
  } finally {
    actionLoading.value = ''
  }
}

async function onCancel(row) {
  try {
    await ElMessageBox.confirm(
      `确认取消任务「${row.title}」？取消后未结算的冻结积分将退回，任务无法恢复`,
      '取消任务',
      {
        confirmButtonText: '确认取消',
        cancelButtonText: '再想想',
        type: 'warning'
      }
    )
  } catch (e) {
    return
  }
  cancelling.value = true
  try {
    await cancelTaskMarketTask(row.id)
    ElMessage.success('任务已取消，剩余冻结积分已退回')
    fetchList()
  } catch (e) {
    /* ignore */
  } finally {
    cancelling.value = false
  }
}

function goCreate() {
  router.push('/tasks-market/create')
}

onMounted(() => {
  fetchList()
})
</script>

<template>
  <div class="my-tasks-page">
    <div class="page-inner">
      <div class="page-header">
        <div class="header-row">
          <div>
            <h1 class="page-title">我发布的任务</h1>
            <p class="page-subtitle">
              管理您创建的推广任务；发布时按总预算冻结积分，结算后从冻结积分中发放
            </p>
          </div>
          <el-button type="primary" @click="goCreate">发布新任务</el-button>
        </div>
      </div>

      <el-card shadow="never">
        <el-alert
          v-if="loadError"
          class="load-error"
          type="error"
          :closable="false"
          show-icon
          :title="loadError"
        >
          <template #default>
            <el-button link type="primary" size="small" @click="fetchList">重新加载</el-button>
          </template>
        </el-alert>
        <el-table
          v-loading="loading"
          :data="list"
          border
          stripe
          style="width: 100%"
          empty-text="还没有发布任务，点击右上角「发布新任务」开始"
        >
          <el-table-column prop="title" label="任务标题" min-width="180" show-overflow-tooltip />
          <el-table-column label="平台" width="110" align="center">
            <template #default="{ row }">{{ platformLabel(row.platform) }}</template>
          </el-table-column>
          <el-table-column label="结算类型" width="140" align="center">
            <template #default="{ row }">{{ settlementLabel(row.settlementType) }}</template>
          </el-table-column>
          <el-table-column label="单价" width="100" align="center">
            <template #default="{ row }">¥{{ row.pricePerUnit }}</template>
          </el-table-column>
          <el-table-column label="冻结/已结算积分" width="150" align="center">
            <template #default="{ row }">
              <span class="points-cell">
                {{ row.frozenPoints ?? 0 }} / {{ row.settledPoints ?? 0 }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="totalSlots" label="总名额" width="90" align="center" />
          <el-table-column label="已接取数" width="100" align="center">
            <template #default="{ row }">
              <span :class="{ 'num-warn': row.acceptedCount >= row.totalSlots }">{{
                row.acceptedCount
              }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="(statusMap[row.status] || {}).type || 'info'" size="small">
                {{ (statusMap[row.status] || {}).text || row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="160">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="230" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="viewDetail(row)">详情</el-button>
              <el-button link type="primary" size="small" @click="openAccepts(row)"
                >接取记录</el-button
              >
              <el-button
                link
                type="danger"
                size="small"
                :loading="cancelling"
                :disabled="row.status === 'completed' || row.status === 'cancelled'"
                @click="onCancel(row)"
              >
                取消
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <PaginationBar
          v-model:page="query.page"
          v-model:size="query.size"
          :total="total"
          @change="onPageChange"
        />
      </el-card>

      <!-- 详情弹窗 -->
      <el-dialog v-model="detailVisible" title="任务详情" width="min(560px, 94vw)" class="resizable-dialog">
        <div v-loading="detailLoading">
          <template v-if="detail">
            <div class="detail-title">{{ detail.title }}</div>
            <div class="detail-desc">{{ detail.description || '暂无描述' }}</div>
            <div class="detail-grid">
              <div class="detail-item">
                <span class="dl">平台</span><span>{{ platformLabel(detail.platform) }}</span>
              </div>
              <div class="detail-item">
                <span class="dl">结算类型</span><span>{{ settlementLabel(detail.settlementType) }}</span>
              </div>
              <div class="detail-item">
                <span class="dl">单价</span><span>¥{{ detail.pricePerUnit }}</span>
              </div>
              <div class="detail-item">
                <span class="dl">总预算</span><span>¥{{ detail.totalBudget }}</span>
              </div>
              <div class="detail-item">
                <span class="dl">冻结积分</span><span>{{ detail.frozenPoints ?? 0 }} 积分</span>
              </div>
              <div class="detail-item">
                <span class="dl">已结算积分</span><span>{{ detail.settledPoints ?? 0 }} 积分</span>
              </div>
              <div class="detail-item">
                <span class="dl">总名额</span><span>{{ detail.totalSlots }}</span>
              </div>
              <div class="detail-item">
                <span class="dl">已接取</span><span>{{ detail.acceptedCount }}</span>
              </div>
              <div class="detail-item">
                <span class="dl">剩余名额</span><span>{{ detail.remainingSlots }}</span>
              </div>
              <div class="detail-item">
                <span class="dl">每人限接</span><span>{{ detail.maxPerUser }}</span>
              </div>
              <div class="detail-item">
                <span class="dl">粉丝限制</span>
                <span>
                  <template v-if="detail.fanLimitMin != null || detail.fanLimitMax != null">
                    {{ detail.fanLimitMin ?? 0 }} ~ {{ detail.fanLimitMax ?? '不限' }}
                  </template>
                  <template v-else>不限</template>
                </span>
              </div>
              <div class="detail-item">
                <span class="dl">截止日期</span><span>{{ formatTime(detail.deadline) }}</span>
              </div>
              <div class="detail-item">
                <span class="dl">状态</span>
                <el-tag :type="(statusMap[detail.status] || {}).type || 'info'" size="small">
                  {{ (statusMap[detail.status] || {}).text || detail.status }}
                </el-tag>
              </div>
            </div>
          </template>
        </div>
        <template #footer>
          <el-button @click="detailVisible = false">关闭</el-button>
          <el-button
            v-if="detail"
            type="primary"
            @click="
              detailVisible = false;
              openAccepts(detail)
            "
            >查看接取记录</el-button
          >
        </template>
      </el-dialog>

      <!-- 接取记录弹窗：审核 / 驳回 / 结算 -->
      <el-dialog
        v-model="acceptsVisible"
        :title="`接取记录 · ${currentTask?.title || ''}`"
        width="min(880px, 94vw)"
        class="resizable-dialog"
      >
        <el-table v-loading="acceptsLoading" :data="acceptsList" border stripe style="width: 100%">
          <el-table-column prop="userName" label="接取人" width="120" show-overflow-tooltip>
            <template #default="{ row }">{{ row.userName || '用户' + row.userId }}</template>
          </el-table-column>
          <el-table-column label="内容URL" min-width="180">
            <template #default="{ row }">
              <el-link
                v-if="row.contentUrl"
                :href="row.contentUrl"
                target="_blank"
                type="primary"
                :underline="false"
              >
                {{ row.contentUrl.length > 32 ? row.contentUrl.slice(0, 32) + '...' : row.contentUrl }}
              </el-link>
              <span v-else class="muted">未提交</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="(acceptStatusMap[row.status] || {}).type || 'info'" size="small">
                {{ (acceptStatusMap[row.status] || {}).text || row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="互动量/单数" width="110" align="center">
            <template #default="{ row }">{{ row.engagementCount ?? 0 }}</template>
          </el-table-column>
          <el-table-column label="收益（积分）" width="140" align="center">
            <template #default="{ row }">
              <span v-if="row.status === 'settled'" class="earnings"
                >+{{ earningsPoints(row) }} 积分</span
              >
              <span v-else-if="row.status === 'approved'" class="earnings-pending"
                >待结算 {{ earningsPoints(row) }} 积分</span
              >
              <span v-else class="muted">-</span>
            </template>
          </el-table-column>
          <el-table-column label="驳回原因" min-width="140" show-overflow-tooltip>
            <template #default="{ row }">
              <span :class="{ muted: !row.rejectReason }">{{ row.rejectReason || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <template v-if="row.status === 'submitted'">
                <el-button
                  link
                  type="primary"
                  size="small"
                  @click="openApprove(row)"
                  >通过</el-button
                >
                <el-button
                  link
                  type="danger"
                  size="small"
                  :loading="actionLoading === 'reject-' + row.id"
                  @click="onReject(row)"
                  >驳回</el-button
                >
              </template>
              <el-button
                v-else-if="row.status === 'approved'"
                link
                type="success"
                size="small"
                :loading="actionLoading === 'settle-' + row.id"
                @click="onSettle(row)"
                >结算</el-button
              >
              <span v-else class="muted">-</span>
            </template>
          </el-table-column>
        </el-table>
        <PaginationBar
          v-model:page="acceptsQuery.page"
          v-model:size="acceptsQuery.size"
          :total="acceptsTotal"
          @change="onAcceptsPageChange"
        />
        <template #footer>
          <el-button @click="acceptsVisible = false">关闭</el-button>
        </template>
      </el-dialog>

      <!-- 审核通过弹窗 -->
      <el-dialog v-model="approveVisible" title="审核通过并核定收益" width="min(520px, 94vw)">
        <el-form label-width="110px">
          <el-form-item label="互动量/单数">
            <el-input-number v-model="approveForm.engagementCount" :min="0" :step="1" />
            <div class="submit-tip">
              结算类型为 CPS 时填成交单数；CPE 填互动量；CPM 填曝光量
            </div>
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="approveVisible = false">取消</el-button>
          <el-button type="primary" :loading="actionLoading === 'approve-' + approveForm.acceptId" @click="confirmApprove"
            >确认通过</el-button
          >
        </template>
      </el-dialog>
    </div>
  </div>
</template>

<style scoped>
.my-tasks-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .my-tasks-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .my-tasks-page {
    padding: 20px 16px 48px;
  }
}
.page-inner {
  max-width: 1240px;
  margin: 0 auto;
}
.page-header {
  margin-bottom: 20px;
}
.header-row {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
}
.page-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text, #1f2937);
  margin: 0 0 8px;
}
.page-subtitle {
  font-size: 14px;
  color: var(--ds-text-secondary, #6b7280);
  margin: 0;
}
.num-warn {
  color: #ef4444;
  font-weight: 700;
}
.muted {
  color: var(--ds-text-tertiary, #9ca3af);
}
.earnings {
  color: #10b981;
  font-weight: 700;
}
.earnings-pending {
  color: #f59e0b;
  font-weight: 600;
}
.points-cell {
  font-weight: 600;
  color: var(--ds-text, #1f2937);
}
.load-error {
  margin-bottom: 12px;
}
.submit-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
  margin-top: 6px;
  line-height: 1.5;
  width: 100%;
}
.detail-title {
  font-size: 17px;
  font-weight: 700;
  color: var(--ds-text, #1f2937);
  margin-bottom: 8px;
}
.detail-desc {
  font-size: 13px;
  color: var(--ds-text-secondary, #6b7280);
  margin-bottom: 16px;
  line-height: 1.6;
}
.detail-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px 16px;
  font-size: 13px;
}
.detail-item {
  display: flex;
  gap: 8px;
}
.dl {
  flex: 0 0 70px;
  color: var(--ds-text-tertiary, #9ca3af);
}
</style>
