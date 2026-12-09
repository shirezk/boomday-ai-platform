<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import {
  getMembershipOrder,
  payMembershipOrder,
  payRechargeOrder,
  createAlipayPayment,
  getOrderPayStatus
} from '../../api/membership'
import { paySubscriptionOrder } from '../../api/subscription'
import { getExperienceStatus } from '../../api/experience'
import { useAuthStore } from '../../store/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const loading = ref(true)
const paying = ref(false)
const order = ref(null)
const payMethod = ref('alipay')
const isExperience = ref(true)
const pollTimer = ref(null)
const pollCount = ref(0)
const successVisible = ref(false)

const ORDER_ID = computed(() => route.query.orderId)

const statusMeta = computed(() => {
  const s = order.value?.status
  if (s === 'paid') return { text: '支付成功', cls: 'success' }
  if (s === 'pending') return { text: '待支付', cls: 'pending' }
  if (s === 'cancelled') return { text: '已取消', cls: 'cancelled' }
  if (s === 'refunded') return { text: '已退款', cls: 'cancelled' }
  return { text: '未知', cls: 'pending' }
})

const amountText = computed(() => {
  if (order.value?.amount != null) return '¥' + Number(order.value.amount).toFixed(2)
  return '--'
})

// 三类订单共用收银台，必须按 planType 区分展示与支付路径
const orderTypeText = computed(() => {
  const type = order.value?.planType
  if (type === 'membership') return '会员升级'
  if (type === 'subscription') return '空间订阅'
  if (type === 'recharge') return '积分充值'
  return '订单'
})

async function fetchOrder() {
  if (!ORDER_ID.value) {
    ElMessage.error('缺少订单参数')
    router.replace('/membership/upgrade')
    return
  }
  loading.value = true
  try {
    order.value = await getMembershipOrder(ORDER_ID.value)
    if (order.value && order.value.status === 'paid') {
      successVisible.value = true
    }
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '订单查询失败')
    }
    router.replace('/membership/upgrade')
  } finally {
    loading.value = false
  }
}

async function handlePay() {
  if (!order.value || order.value.status !== 'pending') return
  if (payMethod.value === 'alipay') {
    paying.value = true
    try {
      const data = await createAlipayPayment(order.value.id)
      const div = document.createElement('div')
      div.innerHTML = data.payForm
      document.body.appendChild(div)
      div.querySelector('form').submit()
    } catch (e) {
      // request.js 已统一提示，避免重复弹错
      if (!e || !e.__notified) {
        ElMessage.error(e?.message || '支付宝支付发起失败，请重试')
      }
      paying.value = false
    }
    return
  }
  paying.value = true
  try {
    let updated
    if (order.value.planType === 'subscription') {
      updated = await paySubscriptionOrder(order.value.id)
    } else if (order.value.planType === 'recharge') {
      updated = await payRechargeOrder(order.value.id)
    } else {
      updated = await payMembershipOrder(order.value.id)
    }
    order.value = { ...order.value, ...(updated || {}), status: 'paid' }
    successVisible.value = true
    ElMessage.success(
      order.value.planType === 'subscription'
        ? '支付成功，空间订阅已生效'
        : order.value.planType === 'recharge'
          ? '支付成功，积分已到账'
          : '支付成功，会员权益已生效'
    )
    try {
      await authStore.fetchMe()
    } catch (e) {}
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '支付失败，请重试')
    }
  } finally {
    paying.value = false
  }
}

function startPolling() {
  stopPolling()
  pollTimer.value = setInterval(async () => {
    if (!order.value || order.value.status !== 'pending') {
      stopPolling()
      return
    }
    pollCount.value++
    if (pollCount.value > 120) {
      stopPolling()
      return
    }
    try {
      const res = await getOrderPayStatus(order.value.id)
      if (res && res.status === 'paid') {
        order.value.status = 'paid'
        if (res.payMethod) order.value.payMethod = res.payMethod
        successVisible.value = true
        stopPolling()
        try {
          await authStore.fetchMe()
        } catch (e) {}
      }
    } catch (e) {}
  }, 3000)
}

function stopPolling() {
  if (pollTimer.value) {
    clearInterval(pollTimer.value)
    pollTimer.value = null
  }
}

function goBack() {
  router.push('/membership/upgrade')
}

function goHome() {
  router.push('/home')
}

onMounted(async () => {
  if (!authStore.userInfo) {
    try {
      await authStore.fetchMe()
    } catch (e) {}
  }
  try {
    const status = await getExperienceStatus()
    isExperience.value = !status || status.experience !== false
  } catch (e) {
    isExperience.value = true
  }
  if (!isExperience.value) {
    payMethod.value = 'alipay'
  }
  await fetchOrder()
  if (order.value && order.value.status === 'pending') {
    startPolling()
  }
})

onUnmounted(() => {
  stopPolling()
})
</script>

<template>
  <div class="payment-page">
    <div class="page-inner">
      <div class="page-header">
        <h1>订单支付</h1>
        <p>请选择支付方式完成订单支付</p>
      </div>

      <div v-loading="loading" class="payment-body">
        <div v-if="order && !loading" class="order-card">
          <div class="order-status">
            <span class="status-tag" :class="statusMeta.cls">{{ statusMeta.text }}</span>
            <span class="order-no">订单号：{{ order.orderNo }}</span>
          </div>

          <div class="order-detail">
            <div class="detail-row">
              <span class="label">商品名称</span>
              <span class="value">{{ order.planName }}</span>
            </div>
            <div class="detail-row">
              <span class="label">订单类型</span>
              <span class="value">{{ orderTypeText }}</span>
            </div>
            <div v-if="order.expireAt" class="detail-row">
              <span class="label">生效到期</span>
              <span class="value">{{ String(order.expireAt).replace('T', ' ').slice(0, 16) }}</span>
            </div>
            <div v-if="order.paidAt" class="detail-row">
              <span class="label">支付时间</span>
              <span class="value">{{ String(order.paidAt).replace('T', ' ').slice(0, 16) }}</span>
            </div>
          </div>

          <div class="amount-box">
            <span class="amount-label">应付金额</span>
            <span class="amount-value">{{ amountText }}</span>
          </div>
        </div>

        <div v-if="order && order.status === 'pending' && !loading" class="pay-method-card">
          <div class="card-title">选择支付方式</div>
          <div class="method-list">
            <div
              class="method-item"
              :class="{ active: payMethod === 'alipay' }"
              @click="payMethod = 'alipay'"
            >
              <div class="method-icon alipay">
                <svg viewBox="0 0 24 24" width="28" height="28" fill="currentColor">
                  <path
                    d="M6 3h12a3 3 0 013 3v9.62c-2.1-.78-4.66-1.74-7.2-2.78.42-.86.76-1.78.98-2.72H14V9h-3.4V7.5H14V6h-3.4V4.6c0-.34-.3-.6-.66-.6h-1.1c-.36 0-.66.26-.66.6V6H5v1.5h3.18V9H5v1.12h3.18c-.22 1.4-.74 2.7-1.5 3.78-1.6-.66-3.18-1.32-4.68-1.84V6a3 3 0 013-3zm12.6 14.5c.94.36 1.84.7 2.4.94V18a3 3 0 01-3 3H6a3 3 0 01-3-3v-3.62c1.5.52 3.08 1.16 4.66 1.82 1.06 1.5 2.5 2.74 4.24 3.5.36-.5.7-1.04.98-1.6-1.18-.5-2.22-1.26-3.06-2.2 1.5.46 3 .92 4.5 1.34.24-.42.46-.86.66-1.3-2.16-.6-4.3-1.24-6.34-1.9.18-.4.34-.8.48-1.22 2.34 1.04 4.86 2.04 6.96 2.92.18-.46.32-.94.42-1.42-2.04-.7-4.2-1.46-6.36-2.2.1-.7.16-1.4.18-2.12H14v-1.12h-3.4V9H14V7.5h-3.4V6H14V4.6c0-.34-.3-.6-.66-.6h-1.1c-.36 0-.66.26-.66.6V6H5v1.5h3.18V9H5v1.12h3.18c-.22 1.4-.74 2.7-1.5 3.78-1.6-.66-3.18-1.32-4.68-1.84V18a3 3 0 003 3h12a3 3 0 003-3v-.5z"
                  />
                </svg>
              </div>
              <div class="method-info">
                <div class="method-name">支付宝</div>
                <div class="method-desc">推荐使用，支持花呗</div>
              </div>
              <div class="method-check">
                <span class="check-dot"></span>
              </div>
            </div>

            <div
              v-if="isExperience"
              class="method-item"
              :class="{ active: payMethod === 'simulate' }"
              @click="payMethod = 'simulate'"
            >
              <div class="method-icon simulate">
                <svg viewBox="0 0 24 24" width="28" height="28" fill="currentColor">
                  <path d="M12 2l2.4 7.4H22l-6.2 4.5 2.4 7.4L12 16.8 5.8 21.3l2.4-7.4L2 9.4h7.6z" />
                </svg>
              </div>
              <div class="method-info">
                <div class="method-name">模拟支付<span class="test-tag">测试</span></div>
                <div class="method-desc">立即到账，用于体验测试</div>
              </div>
              <div class="method-check">
                <span class="check-dot"></span>
              </div>
            </div>
          </div>

          <div v-if="!isExperience" class="pay-mode-tip">
            当前为正式模式，模拟支付已关闭，请使用支付宝完成支付。
          </div>

          <div class="pay-action">
            <el-button
              type="primary"
              size="large"
              class="pay-btn"
              :loading="paying"
              @click="handlePay"
            >
              {{
                paying
                  ? '支付处理中...'
                  : payMethod === 'alipay'
                    ? '使用支付宝支付'
                    : '立即支付 ' + amountText
              }}
            </el-button>
            <el-button text @click="goBack">返回选择套餐</el-button>
          </div>
        </div>

        <div
          v-if="order && order.status === 'paid' && !loading && successVisible"
          class="success-card"
        >
          <div class="success-icon">
            <svg viewBox="0 0 52 52" width="72" height="72" fill="none">
              <circle cx="26" cy="26" r="24" fill="#e8f5e9" />
              <path
                d="M16 27l7 7 14-14"
                stroke="#52c41a"
                stroke-width="4"
                stroke-linecap="round"
                stroke-linejoin="round"
                fill="none"
              />
            </svg>
          </div>
          <h2>支付成功</h2>
          <p>会员权益已生效，可立即享受全部功能</p>
          <div class="success-actions">
            <el-button type="primary" @click="goHome">进入首页</el-button>
            <el-button @click="goBack">返回会员中心</el-button>
          </div>
        </div>

        <div
          v-if="order && (order.status === 'cancelled' || order.status === 'refunded') && !loading"
          class="fail-card"
        >
          <div class="fail-icon">
            <svg viewBox="0 0 52 52" width="64" height="64" fill="none">
              <circle cx="26" cy="26" r="24" fill="#fff1f0" />
              <path
                d="M18 18l16 16M34 18L18 34"
                stroke="#ff4d4f"
                stroke-width="4"
                stroke-linecap="round"
              />
            </svg>
          </div>
          <h2>订单{{ statusMeta.text }}</h2>
          <p>该订单无法继续支付，请重新下单</p>
          <el-button type="primary" @click="goBack">重新选择套餐</el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.payment-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
  background: var(--ds-bg-page);
}

.page-inner {
  max-width: 720px;
  margin: 0 auto;
}

.page-header {
  margin-bottom: 24px;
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

.payment-body {
  animation: fadeInUp 0.5s ease 0.04s both;
}

.order-card {
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius, 12px);
  padding: 24px;
  margin-bottom: 16px;
  box-shadow: 0 2px 8px rgba(26, 24, 20, 0.06);
}

.order-status {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 18px;
  padding-bottom: 16px;
  border-bottom: 1px dashed var(--ds-border);
}

.status-tag {
  font-size: 13px;
  font-weight: 600;
  padding: 4px 12px;
  border-radius: 999px;
}

.status-tag.success {
  color: #52c41a;
  background: rgba(82, 196, 26, 0.1);
}

.status-tag.pending {
  color: var(--ds-primary-dark, #8a5a2b);
  background: rgba(212, 168, 87, 0.12);
}

.status-tag.cancelled {
  color: #ff4d4f;
  background: rgba(255, 77, 79, 0.1);
}

.order-no {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.order-detail {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-bottom: 18px;
}

.detail-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 14px;
}

.detail-row .label {
  color: var(--ds-text-tertiary);
}

.detail-row .value {
  color: var(--ds-text);
  font-weight: 500;
}

.amount-box {
  display: flex;
  align-items: baseline;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 16px;
  border-top: 1px solid var(--ds-border);
}

.amount-label {
  font-size: 14px;
  color: var(--ds-text-secondary);
}

.amount-value {
  font-family: var(--ds-font-display);
  font-size: 32px;
  font-weight: 800;
  color: var(--ds-primary-dark, #8a5a2b);
  letter-spacing: -0.02em;
}

.pay-method-card {
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius, 12px);
  padding: 24px;
  box-shadow: 0 2px 8px rgba(26, 24, 20, 0.06);
}

.card-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 16px;
}

.method-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-bottom: 24px;
}

.method-item {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px 16px;
  border: 1.5px solid var(--ds-border);
  border-radius: 10px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.method-item:hover {
  border-color: var(--ds-primary, #d4a857);
  background: rgba(212, 168, 87, 0.04);
}

.method-item.active {
  border-color: var(--ds-primary, #d4a857);
  background: rgba(212, 168, 87, 0.08);
}

.method-icon {
  width: 44px;
  height: 44px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.method-icon.alipay {
  color: #1677ff;
  background: rgba(22, 119, 255, 0.1);
}

.method-icon.simulate {
  color: var(--ds-primary, #d4a857);
  background: rgba(212, 168, 87, 0.12);
}

.method-info {
  flex: 1;
}

.method-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
}

.method-desc {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-top: 2px;
}

.test-tag {
  display: inline-block;
  margin-left: 6px;
  padding: 1px 6px;
  font-size: 11px;
  font-weight: 600;
  color: #fff;
  background: var(--ds-primary, #d4a857);
  border-radius: 4px;
  vertical-align: middle;
}

.method-check {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  border: 1.5px solid var(--ds-border);
  display: flex;
  align-items: center;
  justify-content: center;
  transition: var(--ds-transition);
}

.method-item.active .method-check {
  border-color: var(--ds-primary, #d4a857);
  background: var(--ds-primary, #d4a857);
}

.check-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: transparent;
  transition: var(--ds-transition);
}

.method-item.active .check-dot {
  background: #fff;
}

.pay-mode-tip {
  margin-top: 12px;
  font-size: 13px;
  color: var(--ds-text-tertiary);
  text-align: center;
}

.pay-action {
  display: flex;
  flex-direction: column;
  gap: 10px;
  align-items: center;
}

.pay-btn {
  width: 100%;
  height: 48px;
  font-size: 16px;
  font-weight: 700;
  border-radius: 10px !important;
  background: linear-gradient(135deg, var(--ds-primary, #d4a857), var(--ds-primary-dark, #8a5a2b));
  border: none;
}

.success-card,
.fail-card {
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius, 12px);
  padding: 48px 24px;
  text-align: center;
  box-shadow: 0 2px 8px rgba(26, 24, 20, 0.06);
  animation: fadeInUp 0.5s ease both;
}

.success-icon,
.fail-icon {
  display: flex;
  justify-content: center;
  margin-bottom: 18px;
}

.success-card h2,
.fail-card h2 {
  font-family: var(--ds-font-display);
  font-size: 22px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 8px;
}

.success-card p,
.fail-card p {
  font-size: 14px;
  color: var(--ds-text-secondary);
  margin: 0 0 24px;
}

.success-actions {
  display: flex;
  gap: 12px;
  justify-content: center;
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
  .payment-page {
    padding: 20px 16px 60px;
  }
  .page-header h1 {
    font-size: 22px;
  }
  .order-card,
  .pay-method-card {
    padding: 18px 16px;
  }
  .amount-value {
    font-size: 26px;
  }
}
</style>
