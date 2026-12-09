<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getDefaultWorkspace } from '../../api/workspace'
import { getMediaQuota } from '../../api/media'
import { getInvoice } from '../../api/billing'
import { getUserOrders } from '../../api/membership'
import {
  listSubscriptionPlans,
  getCurrentSubscription,
  createSubscriptionOrder,
  paySubscriptionOrder,
  listSubscriptionOrders,
  submitInvoiceRequest,
  listInvoiceRequests
} from '../../api/subscription'
import { getExperienceStatus } from '../../api/experience'
import { formatDateTime } from '../../utils/datetime'
import { workspacePlanLabel } from '../../utils/workspacePlans'
import { membershipLevelName } from '../../utils/membershipLevels'
import { useAuthStore } from '../../store/auth'

const authStore = useAuthStore()

const workspace = ref(null)
const router = useRouter()
const route = useRoute()
const plans = ref([])
const current = ref(null)
const orders = ref([])
const invoices = ref([])
const quota = ref(null)
const loading = ref(false)
const actionLoading = ref(false)
const isExperience = ref(true)

// 空间套餐与个人会员等级分开展示，避免「Ultra 会员却显示 free 套餐」的误解
const workspacePlanText = computed(() =>
  workspacePlanLabel(current.value?.planCode || workspace.value?.plan)
)
const personalLevelText = computed(() =>
  membershipLevelName(authStore.userInfo?.membershipLevel || 1)
)

// 已支付订单（订阅+充值）统一用于选单开票
const paidOrders = ref([])
// 页面首次从 query 预选开票订单，提交后刷新不再重复选中
let invoicePreselected = false

const orderForm = reactive({ planCode: 'pro', orderType: 'subscribe', months: 1, seats: 1 })
const invoiceProfile = reactive({
  title: '',
  taxNo: '',
  address: '',
  phone: '',
  bankName: '',
  bankAccount: '',
  email: ''
})
const invoiceForm = reactive({
  orderId: '',
  title: '',
  taxNo: '',
  address: '',
  phone: '',
  bankName: '',
  bankAccount: '',
  email: '',
  amount: '',
  note: ''
})

async function loadAll() {
  loading.value = true
  try {
    const defaultWs = await getDefaultWorkspace()
    const queryWorkspaceId = Number(route.query.workspaceId)
    workspace.value = defaultWs && queryWorkspaceId
      ? { ...defaultWs, id: queryWorkspaceId }
      : defaultWs
    const wsId = workspace.value.id
    const [p, c, o, i, q, paid, profile] = await Promise.all([
      listSubscriptionPlans(),
      getCurrentSubscription(wsId).catch(() => null),
      listSubscriptionOrders(wsId).catch(() => []),
      listInvoiceRequests(wsId).catch(() => []),
      getMediaQuota(wsId).catch(() => null),
      getUserOrders({ page: 1, size: 100, status: 'paid' }).catch(() => null),
      getInvoice().catch(() => null)
    ])
    plans.value = p || []
    current.value = c
    orders.value = o || []
    invoices.value = i || []
    quota.value = q
    // 只保留当前空间的订阅订单与本人的充值订单
    paidOrders.value = ((paid && paid.records) || []).filter(
      (item) =>
        item.status === 'paid' &&
        ['subscription', 'recharge'].includes(item.planType) &&
        (item.planType === 'recharge' || String(item.workspaceId) === String(wsId))
    )
    if (!paidOrders.value.length) {
      paidOrders.value = (orders.value || []).filter((item) => item.status === 'paid')
    }
    if (profile) Object.assign(invoiceProfile, profile)
    // 选择订单后自动带出已保存的 7 项开票资料
    fillInvoiceProfile()
    if (plans.value.length && !plans.value.some((x) => x.code === orderForm.planCode)) {
      orderForm.planCode = plans.value[0].code
    }
    applyQueryPreselect()
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '加载订阅信息失败')
    }
  } finally {
    loading.value = false
  }
}

// 用量账单页保存的开票资料回填到申请表单
function fillInvoiceProfile() {
  Object.keys(invoiceProfile).forEach((key) => {
    if (invoiceProfile[key] != null && invoiceForm[key] === '') {
      invoiceForm[key] = invoiceProfile[key]
    }
  })
}

// 读取来自成员页/订单中心的 query 参数并预选套餐、席位与开票订单
function applyQueryPreselect() {
  const planType = route.query.planType
  if (planType && plans.value.some((item) => item.code === planType)) {
    orderForm.planCode = String(planType)
  }
  const seats = Number(route.query.seats)
  if (seats > 0) {
    orderForm.seats = seats
    orderForm.orderType = 'seats'
  }
  const invoiceOrderId = route.query.invoiceOrderId
  if (invoiceOrderId && !invoicePreselected) {
    invoicePreselected = true
    selectInvoiceOrder(String(invoiceOrderId))
  }
}

function selectPlan(plan) {
  orderForm.planCode = plan.code
}

async function handleCreateOrder() {
  actionLoading.value = true
  try {
    const order = await createSubscriptionOrder({
      workspaceId: workspace.value.id,
      planCode: orderForm.planCode,
      orderType: orderForm.orderType,
      months: Number(orderForm.months),
      seats: Number(orderForm.seats)
    })
    ElMessage.success('订单已创建：' + order.orderNo)
    await loadAll()
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '创建订单失败')
    }
  } finally {
    actionLoading.value = false
  }
}

async function handlePay(row) {
  if (!isExperience.value) {
    ElMessage.warning('当前为正式模式，模拟支付已关闭，请使用在线支付')
    return
  }
  actionLoading.value = true
  try {
    await paySubscriptionOrder(row.id)
    ElMessage.success('支付成功（模拟）')
    await loadAll()
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '支付失败')
    }
  } finally {
    actionLoading.value = false
  }
}

// 正式模式下复用统一收银台完成支付宝支付
function handleOnlinePay(row) {
  router.push({ path: '/membership/payment', query: { orderId: row.id } })
}

function orderTypeLabel(type) {
  if (type === 'subscription_new') return '新购'
  if (type === 'subscription_renew') return '续费'
  if (type === 'subscription_seats') return '席位增购'
  return type || '-'
}

// 选单开票：自动带出订单金额，避免手填金额与订单不一致
function selectInvoiceOrder(orderId) {
  invoiceForm.orderId = orderId || ''
  if (!orderId) {
    invoiceForm.amount = ''
    return
  }
  const order = (paidOrders.value || []).find((o) => String(o.id) === String(orderId))
  if (order && order.amount != null) {
    invoiceForm.amount = String(order.amount)
  }
}

function onInvoiceOrderChange(orderId) {
  selectInvoiceOrder(orderId)
}

// 将已保存的 7 项资料中无法直接入库的字段合并进备注，避免信息丢失
function buildInvoiceNote() {
  const extras = [
    invoiceForm.address ? `注册地址：${invoiceForm.address}` : '',
    invoiceForm.phone ? `电话：${invoiceForm.phone}` : '',
    invoiceForm.bankName ? `开户行：${invoiceForm.bankName}` : '',
    invoiceForm.bankAccount ? `银行账号：${invoiceForm.bankAccount}` : ''
  ].filter(Boolean)
  return [invoiceForm.note, ...extras].filter(Boolean).join('；')
}

async function handleSubmitInvoice() {
  if (!invoiceForm.orderId) {
    ElMessage.warning('请选择要开票的已支付订单')
    return
  }
  if (!invoiceForm.title) {
    ElMessage.warning('请填写发票抬头')
    return
  }
  const order = paidOrders.value.find((o) => String(o.id) === String(invoiceForm.orderId))
  if (!order) {
    ElMessage.warning('订单不存在或未支付，请重新选择')
    return
  }
  if (invoiceForm.amount === '' || Number(invoiceForm.amount) !== Number(order.amount)) {
    ElMessage.warning('开票金额必须与订单金额一致')
    return
  }
  actionLoading.value = true
  try {
    await submitInvoiceRequest({
      workspaceId: workspace.value.id,
      orderId: Number(invoiceForm.orderId),
      title: invoiceForm.title,
      taxNo: invoiceForm.taxNo,
      amount: Number(order.amount),
      email: invoiceForm.email,
      note: buildInvoiceNote()
    })
    ElMessage.success('发票申请已提交')
    invoiceForm.orderId = ''
    invoiceForm.amount = ''
    await loadAll()
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e && e.message ? e.message : '提交失败')
    }
  } finally {
    actionLoading.value = false
  }
}

function statusLabel(status) {
  if (status === 'paid') return '已支付'
  if (status === 'pending') return '待支付'
  if (status === 'issued') return '已开票'
  if (status === 'rejected') return '已驳回'
  return status
}

function formatBytes(bytes) {
  if (bytes === null || bytes === undefined) return '-'
  const value = Number(bytes)
  if (value >= 1073741824) return (value / 1073741824).toFixed(2) + ' GB'
  if (value >= 1048576) return (value / 1048576).toFixed(2) + ' MB'
  if (value >= 1024) return (value / 1024).toFixed(1) + ' KB'
  return value + ' B'
}

onMounted(async () => {
  try {
    const status = await getExperienceStatus()
    isExperience.value = !status || status.experience !== false
  } catch (e) {
    isExperience.value = true
  }
  await loadAll()
})
</script>

<template>
  <div class="subscription-page" v-loading="loading">
    <div class="page-head">
      <div>
        <h2 class="page-title">订阅与发票</h2>
        <p class="page-sub" v-if="workspace">
          {{ workspace.name }} · 空间套餐 {{ workspacePlanText }} · 个人会员 {{ personalLevelText }}
          <span v-if="current && current.currentPeriodEnd"> · 有效期至 {{ formatDateTime(current.currentPeriodEnd) }}</span>
        </p>
      </div>
      <el-tag v-if="quota" :type="quota.exceeded ? 'danger' : 'success'" size="small">
        存储 {{ formatBytes(quota.usedBytes) }} / {{ formatBytes(quota.quotaBytes) }}（{{ quota.percent }}%）
      </el-tag>
    </div>

    <el-card shadow="never" class="section">
      <template #header>选择套餐</template>
      <div class="plan-grid">
        <div
          v-for="plan in plans"
          :key="plan.code"
          class="plan-card"
          :class="{ active: orderForm.planCode === plan.code }"
          @click="selectPlan(plan)"
        >
          <div class="plan-name">{{ plan.name }}</div>
          <div class="plan-price">¥{{ plan.monthlyPrice }}<span>/月</span></div>
          <div class="plan-meta">含 {{ plan.includedPoints }} 积分 · {{ plan.seatLimit }} 席位</div>
        </div>
      </div>
      <div class="order-row">
        <el-select v-model="orderForm.orderType" style="width: 160px">
          <el-option value="subscribe" label="新购" />
          <el-option value="renew" label="续费" />
          <el-option value="seats" label="席位增购" />
        </el-select>
        <el-input-number v-model="orderForm.months" :min="1" :max="24" controls-position="right" />
        <el-input-number v-model="orderForm.seats" :min="1" :max="100" controls-position="right" />
        <el-button type="primary" :loading="actionLoading" @click="handleCreateOrder">创建订单</el-button>
      </div>
    </el-card>

    <el-card shadow="never" class="section">
      <template #header>订阅订单</template>
      <el-table :data="orders" size="small" empty-text="暂无订阅订单">
        <el-table-column prop="orderNo" label="订单号" min-width="180" />
        <el-table-column prop="planName" label="套餐" width="110" />
        <el-table-column label="类型" width="110">
          <template #default="{ row }">{{ orderTypeLabel(row.orderType) }}</template>
        </el-table-column>
        <el-table-column prop="periodMonths" label="周期(月)" width="90" />
        <el-table-column prop="seatCount" label="席位" width="80" />
        <el-table-column prop="amount" label="金额(元)" width="100" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">{{ statusLabel(row.status) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 'pending' && isExperience"
              link
              type="primary"
              size="small"
              @click="handlePay(row)"
            >
              模拟支付
            </el-button>
            <el-button
              v-else-if="row.status === 'pending'"
              link
              type="primary"
              size="small"
              @click="handleOnlinePay(row)"
            >
              去支付
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card shadow="never" class="section">
      <template #header>发票申请</template>
      <div class="invoice-form">
        <el-select
          v-model="invoiceForm.orderId"
          placeholder="选择已支付订单（必选）"
          clearable
          style="width: 300px"
          @change="onInvoiceOrderChange"
        >
          <el-option
            v-for="o in paidOrders"
            :key="o.id"
            :value="String(o.id)"
            :label="`${o.orderNo} · ${o.planType === 'recharge' ? '充值' : '订阅'} · ¥${o.amount}`"
          />
        </el-select>
        <el-input v-model="invoiceForm.title" placeholder="发票抬头" style="width: 220px" />
        <el-input v-model="invoiceForm.taxNo" placeholder="税号(可选)" style="width: 200px" />
        <el-input v-model="invoiceForm.address" placeholder="注册地址(可选)" style="width: 220px" />
        <el-input v-model="invoiceForm.phone" placeholder="电话(可选)" style="width: 160px" />
        <el-input v-model="invoiceForm.bankName" placeholder="开户行(可选)" style="width: 200px" />
        <el-input v-model="invoiceForm.bankAccount" placeholder="银行账号(可选)" style="width: 200px" />
        <el-input v-model="invoiceForm.email" placeholder="接收邮箱(可选)" style="width: 200px" />
        <el-input v-model="invoiceForm.amount" placeholder="金额随订单带出" disabled style="width: 150px" />
        <el-button type="primary" :loading="actionLoading" @click="handleSubmitInvoice">提交申请</el-button>
      </div>
      <p class="invoice-tip">
        已自动带入用量账单中保存的发票资料；开票金额必须与所选订单金额一致。
      </p>
      <el-table :data="invoices" size="small" empty-text="暂无发票申请">
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="title" label="抬头" min-width="180" />
        <el-table-column prop="orderId" label="关联订单" width="110">
          <template #default="{ row }">{{ row.orderId || '-' }}</template>
        </el-table-column>
        <el-table-column prop="amount" label="金额" width="110" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">{{ statusLabel(row.status) }}</template>
        </el-table-column>
        <el-table-column label="申请时间" width="170">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.subscription-page {
  max-width: 1440px;
  margin: 0 auto;
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .subscription-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .subscription-page {
    padding: 20px 16px 48px;
  }
}
.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 16px;
}
.page-title {
  margin: 0 0 4px;
  font-size: 20px;
  font-weight: 600;
}
.page-sub {
  margin: 0;
  font-size: 13px;
  color: var(--ds-text-secondary, #909399);
}
.section {
  margin-bottom: 16px;
}
.plan-grid {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}
.plan-card {
  border: 1px solid var(--ds-border, #ebe5d6);
  border-radius: 10px;
  padding: 14px 18px;
  min-width: 180px;
  cursor: pointer;
  transition: all 0.2s;
}
.plan-card.active {
  border-color: var(--ds-primary, #c8a063);
  box-shadow: 0 4px 14px rgba(200, 160, 99, 0.2);
}
.plan-name {
  font-size: 14px;
  font-weight: 600;
  margin-bottom: 6px;
}
.plan-price {
  font-size: 22px;
  font-weight: 700;
  color: var(--ds-primary, #c8a063);
}
.plan-price span {
  font-size: 12px;
  font-weight: 400;
  color: var(--ds-text-secondary, #909399);
}
.plan-meta {
  margin-top: 6px;
  font-size: 12px;
  color: var(--ds-text-secondary, #909399);
}
.order-row,
.invoice-form {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.invoice-form {
  margin-bottom: 12px;
}
.invoice-tip {
  margin: 0 0 12px;
  font-size: 12px;
  color: var(--ds-text-secondary, #909399);
}
</style>
