<script setup>
import { onMounted, ref, computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Coin, Promotion, CircleCheckFilled } from '@element-plus/icons-vue'
import {
  getRechargePlans,
  createRechargeOrder,
  payRechargeOrder,
  getRechargeOrders,
  cancelOrder
} from '../../api/membership'
import { getExperienceStatus } from '../../api/experience'
import { getPoints } from '../../api/generate'
import { formatDateTime } from '../../utils/datetime'
import { membershipLevelShortName } from '../../utils/membershipLevels'

const router = useRouter()

const balance = ref(0)
const plans = ref([])
const orders = ref([])
const ordersTotal = ref(0)
const ordersPage = ref(1)
const ordersSize = ref(5)
const loadingPlans = ref(false)
const loadingOrders = ref(false)
const paying = ref(false)
const currentPlan = ref(null)
const orderDialogVisible = ref(false)
const lastOrder = ref(null)
const isExperience = ref(true)
const cancellingId = ref(null)

const formatTime = (val) => formatDateTime(val, '-')

// 单价按实际到账积分（购买 + 赠送）计算，避免赠送越多单价越高的错觉
const unitPrice = (plan) => {
  const credits = (Number(plan.credits) || 0) + (Number(plan.bonus) || 0)
  if (!plan.price || credits <= 0) return '-'
  return ((Number(plan.price) / credits) * 1000).toFixed(2)
}

const formatAmount = (val) => {
  const num = Number(val)
  return Number.isFinite(num) ? num.toFixed(2) : '-'
}

async function fetchBalance() {
  try {
    balance.value = await getPoints()
  } catch (e) {
    /* ignore */
  }
}

async function fetchPlans() {
  loadingPlans.value = true
  try {
    plans.value = (await getRechargePlans()) || []
  } finally {
    loadingPlans.value = false
  }
}

async function fetchOrders() {
  loadingOrders.value = true
  try {
    const res = await getRechargeOrders({ page: ordersPage.value, size: ordersSize.value })
    orders.value = (res && res.records) || []
    ordersTotal.value = (res && res.total) || 0
  } finally {
    loadingOrders.value = false
  }
}

function onOrderPageChange(p) {
  ordersPage.value = p
  fetchOrders()
}

// 待支付订单继续支付
function goPay(row) {
  router.push({ path: '/membership/payment', query: { orderId: row.id } })
}

// 取消待支付订单后刷新列表
async function handleCancelOrder(row) {
  try {
    await ElMessageBox.confirm(`确认取消订单「${row.orderNo}」？`, '取消订单', {
      confirmButtonText: '确认取消',
      cancelButtonText: '再想想',
      type: 'warning'
    })
  } catch (e) {
    return
  }
  cancellingId.value = row.id
  try {
    await cancelOrder(row.id)
    ElMessage.success('订单已取消')
    fetchOrders()
  } catch (e) {
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '取消失败')
    }
  } finally {
    cancellingId.value = null
  }
}

function goOrderCenter() {
  router.push('/membership/orders')
}

async function fetchExperienceStatus() {
  try {
    const status = await getExperienceStatus()
    isExperience.value = !status || status.experience !== false
  } catch (e) {
    isExperience.value = true
  }
}

function onSelectPlan(plan) {
  currentPlan.value = plan
  const summary =
    `套餐：${plan.name}\n积分：${(plan.credits || 0) + (plan.bonus || 0)} 积分` +
    (plan.bonus ? `（含赠送 ${plan.bonus}）` : '') +
    `\n价格：¥${plan.price}`
  if (!isExperience.value) {
    ElMessageBox.confirm(summary, '创建充值订单', {
      confirmButtonText: '创建订单并去支付',
      cancelButtonText: '取消',
      type: 'info'
    })
      .then(async () => {
        paying.value = true
        try {
          const order = await createRechargeOrder(plan.id)
          router.push({ path: '/membership/payment', query: { orderId: order.id } })
        } catch (e) {
          /* ignore */
        } finally {
          paying.value = false
        }
      })
      .catch(() => {})
    return
  }
  ElMessageBox.confirm(summary, '确认充值', {
    confirmButtonText: '确认支付（模拟）',
    cancelButtonText: '取消',
    type: 'info'
  })
    .then(async () => {
      paying.value = true
      try {
        const order = await createRechargeOrder(plan.id)
        await payRechargeOrder(order.id)
        lastOrder.value = order
        orderDialogVisible.value = true
        ElMessage.success('支付成功，积分已到账')
        fetchBalance()
        fetchOrders()
      } catch (e) {
        /* ignore */
      } finally {
        paying.value = false
      }
    })
    .catch(() => {})
}

const balanceDisplay = computed(() => Number(balance.value || 0).toLocaleString())

onMounted(() => {
  fetchBalance()
  fetchPlans()
  fetchOrders()
  fetchExperienceStatus()
})
</script>

<template>
  <div class="recharge-page">
    <div class="page-inner">
      <!-- 顶部余额卡片 -->
      <div class="balance-card">
        <div class="balance-left">
          <div class="balance-label">当前积分余额</div>
          <div class="balance-value">
            <span class="num">{{ balanceDisplay }}</span>
            <span class="unit">积分</span>
          </div>
          <div class="balance-actions">
            <el-button size="small" @click="router.push('/credits/center')">查看明细</el-button>
          </div>
        </div>
        <div class="balance-deco">
          <el-icon :size="64" color="#ffffff66"><Coin /></el-icon>
        </div>
      </div>

      <!-- 套餐网格 -->
      <div class="section-title">
        <span>充值套餐</span>
        <span class="section-sub">选择适合您的积分包，即时到账</span>
      </div>
      <div v-loading="loadingPlans" class="plans-grid">
        <div
          v-for="plan in plans"
          :key="plan.id"
          class="plan-card"
          :class="{ featured: plan.sortOrder === 3 }"
        >
          <div v-if="plan.bonus > 0" class="plan-badge">赠送 {{ plan.bonus }}</div>
          <div class="plan-name">{{ plan.name }}</div>
          <div class="plan-credits">
            <span class="credits-num">{{ (plan.credits || 0) + (plan.bonus || 0) }}</span>
            <span class="credits-unit">积分</span>
          </div>
          <div class="plan-unit">¥{{ unitPrice(plan) }} / 千积分</div>
          <div class="plan-price">¥{{ formatAmount(plan.price) }}</div>
          <el-button type="primary" class="plan-btn" :loading="paying" @click="onSelectPlan(plan)">
            立即充值
          </el-button>
        </div>
        <el-empty
          v-if="!loadingPlans && plans.length === 0"
          description="暂无充值套餐"
          style="grid-column: 1 / -1"
        />
      </div>

      <!-- 升级会员享积分折扣 引导卡片 -->
      <el-card class="upgrade-guide-card" shadow="hover">
        <div class="guide-content">
          <div class="guide-icon">
            <el-icon size="48"><Promotion /></el-icon>
          </div>
          <div class="guide-text">
            <h3>升级会员享积分折扣</h3>
            <p>
              {{ membershipLevelShortName(2) }} 会员 8 折 /
              {{ membershipLevelShortName(3) }} 会员 7 折 /
              {{ membershipLevelShortName(4) }} 会员 6 折，消耗积分更省
            </p>
          </div>
          <el-button type="primary" @click="$router.push('/membership/upgrade')"
            >查看会员套餐</el-button
          >
        </div>
      </el-card>

      <!-- 最近充值订单 -->
      <div class="section-title">
        <span>最近充值订单</span>
        <span class="section-sub">仅展示积分充值订单，会员与订阅订单请到订单中心查看</span>
        <el-button class="section-action" link type="primary" @click="goOrderCenter">
          订单中心 →
        </el-button>
      </div>
      <el-card shadow="never">
        <el-table v-loading="loadingOrders" :data="orders" border stripe style="width: 100%">
          <el-table-column prop="orderNo" label="订单号" min-width="200" />
          <el-table-column prop="planName" label="套餐" min-width="120" />
          <el-table-column prop="credits" label="积分" width="100" align="center">
            <template #default="{ row }">
              <span class="credits-badge">{{ row.credits }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="amount" label="金额" width="100" align="center">
            <template #default="{ row }">¥{{ row.amount }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag
                :type="
                  row.status === 'paid' ? 'success' : row.status === 'pending' ? 'warning' : 'info'
                "
              >
                {{
                  { paid: '已支付', pending: '待支付', cancelled: '已取消', refunded: '已退款' }[
                    row.status
                  ] || row.status
                }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <div v-if="row.status === 'pending'" class="order-actions">
                <el-button link type="primary" size="small" @click="goPay(row)">去支付</el-button>
                <el-button
                  link
                  type="danger"
                  size="small"
                  :loading="cancellingId === row.id"
                  @click="handleCancelOrder(row)"
                >
                  取消订单
                </el-button>
              </div>
              <span v-else class="order-muted">-</span>
            </template>
          </el-table-column>
        </el-table>
        <div class="pagination">
          <el-pagination
            v-model:current-page="ordersPage"
            v-model:page-size="ordersSize"
            background
            layout="prev, pager, next"
            :total="ordersTotal"
            @current-change="onOrderPageChange"
          />
        </div>
      </el-card>

      <!-- 支付成功提示 -->
      <el-dialog v-model="orderDialogVisible" title="支付成功" width="min(420px, 94vw)">
        <div class="pay-success">
          <el-icon :size="52" color="#10b981"><CircleCheckFilled /></el-icon>
          <div class="pay-title">充值成功</div>
          <div v-if="lastOrder" class="pay-detail">
            订单号：{{ lastOrder.orderNo }}<br />
            积分已到账，请刷新查看余额
          </div>
        </div>
        <template #footer>
          <el-button type="primary" @click="orderDialogVisible = false">完成</el-button>
        </template>
      </el-dialog>
    </div>
  </div>
</template>

<style scoped>
.recharge-page {
  width: 100%;
  box-sizing: border-box;
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.recharge-page .page-inner {
  max-width: 1180px;
  margin: 0 auto;
}

.balance-card {
  position: relative;
  overflow: hidden;
  background: linear-gradient(135deg, var(--ds-primary) 0%, var(--ds-primary-dark) 100%);
  border-radius: var(--ds-radius-lg);
  padding: 28px 32px;
  color: #fff;
  display: flex;
  justify-content: space-between;
  align-items: center;
  box-shadow: 0 18px 40px -18px rgba(77, 107, 254, 0.55);
}

.balance-label {
  font-size: 13px;
  opacity: 0.85;
  margin-bottom: 8px;
}

.balance-value .num {
  font-family: var(--ds-font-display);
  font-size: 40px;
  font-weight: 800;
  letter-spacing: -0.02em;
}

.balance-value .unit {
  font-size: 14px;
  margin-left: 6px;
  opacity: 0.85;
}

.balance-actions {
  margin-top: 14px;
}

.balance-deco {
  opacity: 0.6;
}

.section-title {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin: 32px 0 16px;
  font-family: var(--ds-font-display);
  font-size: 18px;
  font-weight: 700;
  color: var(--ds-text);
}

.section-sub {
  font-size: 13px;
  font-weight: 400;
  color: var(--ds-text-tertiary);
}

.section-action {
  margin-left: auto;
  font-size: 13px;
}

.order-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.order-muted {
  color: var(--ds-text-tertiary);
}

.plans-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 18px;
}

.plan-card {
  position: relative;
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
  padding: 24px 20px;
  text-align: center;
  transition: var(--ds-transition);
}

.plan-card:hover {
  transform: translateY(-4px);
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow-hover);
}

.plan-card.featured {
  border-color: var(--ds-primary);
  background: linear-gradient(180deg, rgba(77, 107, 254, 0.05), #fff);
}

.plan-badge {
  position: absolute;
  top: 12px;
  right: 12px;
  background: #ff7a45;
  color: #fff;
  font-size: 11px;
  font-weight: 700;
  padding: 2px 8px;
  border-radius: 999px;
}

.plan-name {
  font-weight: 700;
  font-size: 16px;
  color: var(--ds-text);
  margin-bottom: 14px;
}

.plan-credits {
  margin-bottom: 6px;
}

.credits-num {
  font-family: var(--ds-font-display);
  font-size: 32px;
  font-weight: 800;
  color: var(--ds-primary);
}

.credits-unit {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin-left: 4px;
}

.plan-unit {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  margin-bottom: 14px;
}

.plan-price {
  font-family: var(--ds-font-display);
  font-size: 22px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 16px;
}

.plan-btn {
  width: 100%;
}

.credits-badge {
  display: inline-block;
  padding: 2px 10px;
  border-radius: 12px;
  background: #fffbeb;
  color: #d97706;
  font-weight: 600;
  font-size: 13px;
}

.pagination {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}

.pay-success {
  text-align: center;
  padding: 12px 0;
}

.pay-title {
  font-family: var(--ds-font-display);
  font-size: 20px;
  font-weight: 700;
  margin: 12px 0 8px;
  color: var(--ds-text);
}

.pay-detail {
  color: var(--ds-text-secondary);
  font-size: 13px;
  line-height: 1.8;
}

/* 升级会员引导卡片 */
.upgrade-guide-card {
  margin-top: 32px;
  border: 1px solid rgba(201, 123, 58, 0.18);
  border-radius: var(--ds-radius-lg);
  background: linear-gradient(135deg, rgba(212, 168, 87, 0.08), rgba(201, 123, 58, 0.05));
  transition: var(--ds-transition);
}

.upgrade-guide-card:hover {
  box-shadow: var(--ds-shadow-hover);
  border-color: rgba(201, 123, 58, 0.35);
}

.upgrade-guide-card :deep(.el-card__body) {
  padding: 24px 28px;
}

.guide-content {
  display: flex;
  align-items: center;
  gap: 20px;
}

.guide-icon {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 64px;
  height: 64px;
  border-radius: 50%;
  background: linear-gradient(135deg, rgba(212, 168, 87, 0.18), rgba(201, 123, 58, 0.12));
  color: var(--ds-primary, #c97b3a);
}

.guide-text {
  flex: 1;
  min-width: 0;
}

.guide-text h3 {
  margin: 0 0 6px;
  font-family: var(--ds-font-display);
  font-size: 18px;
  font-weight: 700;
  color: var(--ds-text);
}

.guide-text p {
  margin: 0;
  font-size: 13px;
  color: var(--ds-text-secondary);
  line-height: 1.6;
}

.upgrade-guide-card .el-button {
  flex-shrink: 0;
}

@media (max-width: 920px) {
  .plans-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  .guide-content {
    flex-direction: column;
    text-align: center;
    gap: 14px;
  }
  .guide-text p {
    text-align: center;
  }
}

@media (max-width: 768px) {
  .balance-card {
    flex-direction: column;
    align-items: flex-start;
    gap: 12px;
  }
  .balance-deco {
    display: none;
  }
  .plans-grid {
    grid-template-columns: 1fr;
  }
}
</style>
