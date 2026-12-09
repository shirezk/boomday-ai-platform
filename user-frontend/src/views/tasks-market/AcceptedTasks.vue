<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import PaginationBar from '../../components/PaginationBar.vue'
import { getMyAcceptedTasks, submitTaskMarketContent } from '../../api/taskMarket'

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
  pending: { text: '待提交', type: 'info' },
  submitted: { text: '已提交', type: 'warning' },
  approved: { text: '已通过', type: 'success' },
  rejected: { text: '已拒绝', type: 'danger' },
  settled: { text: '已结算', type: 'success' },
  cancelled: { text: '已取消', type: 'info' }
}

const loading = ref(false)
// 请求错误态：与「暂无数据」区分，避免接口失败时误显示为空列表
const loadError = ref('')
const list = ref([])
const total = ref(0)
const query = reactive({ page: 1, size: 10 })
const router = useRouter()

// 结算类型中文说明
const SETTLEMENT_LABELS = {
  CPS: 'CPS 按成交单数',
  CPE: 'CPE 按互动量',
  CPM: 'CPM 按千次曝光'
}

function settlementLabel(code) {
  return SETTLEMENT_LABELS[code] || code || '-'
}

const submitVisible = ref(false)
const submitLoading = ref(false)
const submitForm = reactive({ acceptId: null, contentUrl: '' })

async function fetchList() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await getMyAcceptedTasks({ page: query.page, size: query.size })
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

function canSubmit(row) {
  return row.status === 'pending' || row.status === 'rejected'
}

// 结算收益按 1 元 = 1 积分发放到积分账户
function earningsPoints(row) {
  const val = Number(row.earnings || 0)
  return Math.round(val)
}

function goCredits() {
  router.push('/credits/center')
}

function openSubmit(row) {
  submitForm.acceptId = row.id
  submitForm.contentUrl = row.contentUrl || ''
  submitVisible.value = true
}

async function confirmSubmit() {
  if (!submitForm.contentUrl || !submitForm.contentUrl.trim()) {
    ElMessage.warning('请输入内容URL')
    return
  }
  submitLoading.value = true
  try {
    await submitTaskMarketContent(submitForm.acceptId, submitForm.contentUrl.trim())
    ElMessage.success('提交成功，等待审核')
    submitVisible.value = false
    fetchList()
  } catch (e) {
    /* ignore */
  } finally {
    submitLoading.value = false
  }
}

onMounted(() => {
  fetchList()
})
</script>

<template>
  <div class="accepted-tasks-page">
    <div class="page-inner">
      <div class="page-header">
        <h1 class="page-title">我接取的任务</h1>
        <p class="page-subtitle">
          提交您发布的推广内容链接；结算收益按 1 元 = 1 积分发放到积分账户
        </p>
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
        <el-table v-loading="loading" :data="list" border stripe style="width: 100%">
          <el-table-column
            prop="taskTitle"
            label="任务标题"
            min-width="170"
            show-overflow-tooltip
          />
          <el-table-column label="平台" width="100" align="center">
            <template #default="{ row }">{{ platformLabel(row.platform) }}</template>
          </el-table-column>
          <el-table-column label="结算类型" width="140" align="center">
            <template #default="{ row }">{{ settlementLabel(row.settlementType) }}</template>
          </el-table-column>
          <el-table-column label="单价" width="90" align="center">
            <template #default="{ row }">¥{{ row.pricePerUnit }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="(statusMap[row.status] || {}).type || 'info'" size="small">
                {{ (statusMap[row.status] || {}).text || row.status }}
              </el-tag>
            </template>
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
                {{
                  row.contentUrl.length > 40 ? row.contentUrl.slice(0, 40) + '...' : row.contentUrl
                }}
              </el-link>
              <span v-else class="muted">未提交</span>
            </template>
          </el-table-column>
          <el-table-column label="收益（积分）" width="150" align="center">
            <template #default="{ row }">
              <template v-if="row.status === 'settled'">
                <el-link type="success" :underline="false" @click="goCredits">
                  +{{ earningsPoints(row) }} 积分
                </el-link>
                <div class="earnings-sub">约 ¥{{ row.earnings ?? '0.00' }}</div>
              </template>
              <template v-else-if="row.status === 'approved'">
                <span class="earnings-pending">待结算 {{ earningsPoints(row) }} 积分</span>
              </template>
              <span v-else class="muted">-</span>
            </template>
          </el-table-column>
          <el-table-column label="驳回原因" min-width="160" show-overflow-tooltip>
            <template #default="{ row }">
              <span :class="{ muted: !row.rejectReason }">{{ row.rejectReason || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="结算时间" width="160">
            <template #default="{ row }">{{ row.settledAt ? formatTime(row.settledAt) : '-' }}</template>
          </el-table-column>
          <el-table-column label="接取时间" width="160">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                size="small"
                :disabled="!canSubmit(row)"
                @click="openSubmit(row)"
              >
                提交内容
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

      <!-- 提交内容URL弹窗 -->
      <el-dialog v-model="submitVisible" title="提交发布内容URL" width="min(520px, 94vw)">
        <el-form label-width="100px">
          <el-form-item label="内容URL">
            <el-input
              v-model="submitForm.contentUrl"
              placeholder="请输入推广内容发布链接，例如 https://..."
              clearable
            />
            <div class="submit-tip">提交后状态将变为「已提交」，等待任务发布者审核结算</div>
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="submitVisible = false">取消</el-button>
          <el-button type="primary" :loading="submitLoading" @click="confirmSubmit"
            >确认提交</el-button
          >
        </template>
      </el-dialog>
    </div>
  </div>
</template>

<style scoped>
.accepted-tasks-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .accepted-tasks-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .accepted-tasks-page {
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
.muted {
  color: var(--ds-text-tertiary, #9ca3af);
}
.earnings {
  color: #10b981;
  font-weight: 700;
}
.earnings-sub {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
}
.earnings-pending {
  color: #f59e0b;
  font-weight: 600;
}
.load-error {
  margin-bottom: 12px;
}
.submit-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9ca3af);
  margin-top: 6px;
}
</style>
