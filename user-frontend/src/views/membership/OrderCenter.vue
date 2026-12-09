<script setup>
import { onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import { Refresh } from '@element-plus/icons-vue'
import { getUserOrders, getMembershipOrder, cancelOrder } from '../../api/membership'
import PaginationBar from '../../components/PaginationBar.vue'
import PageState from '../../components/PageState.vue'
import { formatDateTime } from '../../utils/datetime'

const router = useRouter()
const route = useRoute()

const loading = ref(false)
// 加载失败时保留错误态和重试入口
const loadError = ref(false)
const orders = ref([])
const total = ref(0)

const VALID_STATUS = ['pending', 'paid', 'cancelled', 'refunded']
const initialStatus = VALID_STATUS.includes(String(route.query.status || ''))
  ? String(route.query.status)
  : ''
const query = ref({ page: 1, size: 10, status: initialStatus })

const statusOptions = [
  { label: '全部', value: '' },
  { label: '待支付', value: 'pending' },
  { label: '已支付', value: 'paid' },
  { label: '已取消', value: 'cancelled' },
  { label: '已退款', value: 'refunded' }
]

const STATUS_META = {
  pending: { text: '待支付', type: 'warning' },
  paid: { text: '已支付', type: 'success' },
  cancelled: { text: '已取消', type: 'info' },
  refunded: { text: '已退款', type: 'danger' }
}

function statusText(status) {
  return (STATUS_META[status] && STATUS_META[status].text) || status || '-'
}

function statusType(status) {
  return (STATUS_META[status] && STATUS_META[status].type) || 'info'
}

function planTypeText(planType) {
  if (planType === 'membership') return '会员升级'
  if (planType === 'subscription') return '空间订阅'
  if (planType === 'recharge') return '积分充值'
  return '订单'
}

function planTypeTag(planType) {
  if (planType === 'membership') return 'warning'
  if (planType === 'subscription') return 'primary'
  return 'success'
}

function formatAmount(val) {
  if (val == null) return '¥0.00'
  return '¥' + Number(val).toFixed(2)
}

function formatTime(val) {
  return formatDateTime(val, '-')
}

// 仅订阅与充值订单支持开票，会员订单在开票页不可选，避免死链
function canInvoice(row) {
  return (
    !!row &&
    row.status === 'paid' &&
    ['subscription', 'recharge'].includes(String(row.planType || ''))
  )
}

async function fetchOrders() {
  loading.value = true
  loadError.value = false
  try {
    const params = { page: query.value.page, size: query.value.size }
    if (query.value.status) params.status = query.value.status
    const res = await getUserOrders(params)
    orders.value = (res && res.records) || []
    total.value = (res && res.total) || 0
  } catch (e) {
    orders.value = []
    total.value = 0
    loadError.value = true
  } finally {
    loading.value = false
  }
}

function onStatusChange() {
  query.value.page = 1
  fetchOrders()
}

function onRefresh() {
  fetchOrders()
}

function onPageChange() {
  fetchOrders()
}

function goPay(orderId) {
  router.push({ path: '/membership/payment', query: { orderId } })
}

/* ---------- 订单详情 / 开票 / 续费 ---------- */
const detailVisible = ref(false)
const detailLoading = ref(false)
const detailOrder = ref(null)

async function openDetail(row) {
  detailVisible.value = true
  detailLoading.value = true
  detailOrder.value = row
  try {
    detailOrder.value = (await getMembershipOrder(row.id)) || row
  } catch (e) {
    detailOrder.value = row
  } finally {
    detailLoading.value = false
  }
}

// 携带订单号与工作空间跳转订阅/发票页，自动选中该已支付订单并带出金额
function goInvoice(row) {
  const orderId = row && row.id ? row.id : null
  const query = orderId ? { invoiceOrderId: orderId } : {}
  if (row && row.workspaceId) {
    query.workspaceId = row.workspaceId
  }
  router.push({ path: '/billing/subscription', query })
}

// 按订单类型回到对应的续费/充值页面
function goRenew(row) {
  if (row.planType === 'subscription') {
    router.push('/billing/subscription')
    return
  }
  if (row.planType === 'recharge') {
    router.push('/credits/recharge')
    return
  }
  router.push('/membership/upgrade')
}

async function handleCancel(orderId) {
  try {
    await cancelOrder(orderId)
    ElMessage.success('订单已取消')
    fetchOrders()
  } catch (e) {
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '取消失败')
    }
  }
}

onMounted(async () => {
  await fetchOrders()
  // 从积分明细/通知带 orderId 跳转时，直接打开订单详情
  if (route.query.orderId) {
    const orderId = Number(route.query.orderId)
    const target = orders.value.find((o) => String(o.id) === String(orderId))
    // 订单不在当前分页时也直接按 ID 查询详情
    openDetail(target || { id: orderId })
  }
})

// 已在订单中心时通过 query 打开指定订单详情
watch(
  () => route.query.orderId,
  (orderId) => {
    if (!orderId) return
    const target = orders.value.find((o) => String(o.id) === String(orderId))
    openDetail(target || { id: Number(orderId) })
  }
)

// 从其他页面被拦截跳转过来时，按 query 切换状态筛选
watch(
  () => route.query.status,
  (status) => {
    const next = VALID_STATUS.includes(String(status || '')) ? String(status) : ''
    if (next === query.value.status) return
    query.value.status = next
    query.value.page = 1
    fetchOrders()
  }
)
</script>

<template>
  <div class="order-center-page">
    <div class="page-inner">
      <div class="page-header">
        <h1>订单中心</h1>
        <p>查看和管理您的全部订单</p>
      </div>

      <el-alert
        v-if="query.status === 'pending'"
        class="pending-alert"
        type="warning"
        :closable="false"
        show-icon
        title="待支付订单请在 24 小时内完成支付或取消，超时将自动取消"
      />

      <div class="toolbar">
        <el-select
          v-model="query.status"
          placeholder="全部状态"
          style="width: 160px"
          @change="onStatusChange"
        >
          <el-option
            v-for="opt in statusOptions"
            :key="opt.value"
            :label="opt.label"
            :value="opt.value"
          />
        </el-select>
        <el-button :icon="Refresh" @click="onRefresh">刷新</el-button>
      </div>

      <div class="table-card">
        <PageState
          :loading="loading"
          :error="loadError"
          :empty="!orders.length"
          @retry="fetchOrders"
        >
          <template #empty>
            <el-empty description="暂无订单数据" />
          </template>
        <el-table :data="orders" stripe style="width: 100%">
          <el-table-column label="订单号" min-width="190" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="order-no">{{ row.orderNo }}</span>
            </template>
          </el-table-column>
          <el-table-column label="商品" min-width="190">
            <template #default="{ row }">
              <div class="goods-cell">
                <span class="goods-name">{{ row.planName }}</span>
                <el-tag size="small" :type="planTypeTag(row.planType)" effect="plain">
                  {{ planTypeText(row.planType) }}
                </el-tag>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="金额" width="120" align="right">
            <template #default="{ row }">
              <span class="amount">{{ formatAmount(row.amount) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="160">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)" size="small">{{
                statusText(row.status)
              }}</el-tag>
              <div v-if="row.status === 'pending'" class="pending-tip">
                请在24小时内完成支付，超时将自动取消
              </div>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="240">
            <template #default="{ row }">
              <div class="action-cell">
                <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
                <template v-if="row.status === 'pending'">
                  <el-button type="primary" size="small" @click="goPay(row.id)">去支付</el-button>
                  <el-popconfirm
                    title="确定取消该订单吗？"
                    confirm-button-text="确定"
                    cancel-button-text="再想想"
                    @confirm="handleCancel(row.id)"
                  >
                    <template #reference>
                      <el-button size="small">取消订单</el-button>
                    </template>
                  </el-popconfirm>
                </template>
                <template v-else-if="row.status === 'paid'">
                  <el-button
                    v-if="canInvoice(row)"
                    link
                    type="primary"
                    size="small"
                    @click="goInvoice(row)"
                    >去开票</el-button
                  >
                  <el-button link type="primary" size="small" @click="goRenew(row)">续费</el-button>
                </template>
              </div>
            </template>
          </el-table-column>
        </el-table>

        <PaginationBar
          v-model:page="query.page"
          v-model:size="query.size"
          :total="total"
          @change="onPageChange"
        />
        </PageState>
      </div>

      <!-- 订单详情 -->
      <el-dialog v-model="detailVisible" title="订单详情" width="min(520px, 94vw)">
        <div v-loading="detailLoading">
          <el-descriptions v-if="detailOrder" :column="1" border>
            <el-descriptions-item label="订单号">
              {{ detailOrder.orderNo || '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="订单类型">
              {{ planTypeText(detailOrder.planType) }}
            </el-descriptions-item>
            <el-descriptions-item label="商品">
              {{ detailOrder.planName || '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="金额">
              {{ formatAmount(detailOrder.amount) }}
            </el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag :type="statusType(detailOrder.status)" size="small">
                {{ statusText(detailOrder.status) }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="创建时间">
              {{ formatTime(detailOrder.createTime) }}
            </el-descriptions-item>
            <el-descriptions-item v-if="detailOrder.paidAt" label="支付时间">
              {{ formatTime(detailOrder.paidAt) }}
            </el-descriptions-item>
            <el-descriptions-item v-if="detailOrder.expireAt" label="权益到期">
              {{ formatTime(detailOrder.expireAt) }}
            </el-descriptions-item>
            <el-descriptions-item v-if="detailOrder.credits" label="积分">
              {{ detailOrder.credits }}
            </el-descriptions-item>
          </el-descriptions>
        </div>
        <template #footer>
          <el-button @click="detailVisible = false">关闭</el-button>
          <template v-if="detailOrder && detailOrder.status === 'paid'">
            <el-button v-if="canInvoice(detailOrder)" @click="goInvoice(detailOrder)"
              >去开票</el-button
            >
            <el-button type="primary" @click="goRenew(detailOrder)">续费</el-button>
          </template>
        </template>
      </el-dialog>
    </div>
  </div>
</template>

<style scoped>
.order-center-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
  background: var(--ds-bg-page);
}

.page-inner {
  max-width: 1100px;
  margin: 0 auto;
}

.page-header {
  margin-bottom: 20px;
  animation: fadeInUp 0.5s ease both;
}

.page-header h1 {
  font-family: var(--ds-font-display);
  font-size: 26px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 6px;
}

.page-header p {
  font-size: 14px;
  color: var(--ds-text-secondary);
  margin: 0;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
  animation: fadeInUp 0.5s ease 0.04s both;
}

.pending-alert {
  margin-bottom: 14px;
}

.table-card {
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius, 12px);
  padding: 20px;
  box-shadow: 0 2px 8px rgba(26, 24, 20, 0.06);
  animation: fadeInUp 0.5s ease 0.08s both;
}

.order-no {
  font-family: var(--ds-font-mono);
  font-size: 13px;
  color: var(--ds-text);
}

.goods-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.goods-name {
  font-size: 13px;
  color: var(--ds-text);
  font-weight: 500;
}

.amount {
  font-family: var(--ds-font-display);
  font-size: 15px;
  font-weight: 700;
  color: var(--ds-primary-dark, #8a5a2b);
}

.pending-tip {
  margin-top: 4px;
  font-size: 11px;
  color: var(--ds-text-tertiary);
  line-height: 1.4;
}

.action-cell {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.no-action {
  color: var(--ds-text-tertiary);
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
  .order-center-page {
    padding: 20px 14px 60px;
  }
  .page-header h1 {
    font-size: 22px;
  }
  .table-card {
    padding: 12px 10px;
  }
  .toolbar {
    flex-wrap: wrap;
  }
}
</style>
