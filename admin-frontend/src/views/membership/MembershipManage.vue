<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import * as echarts from 'echarts'
import { ElMessage, ElMessageBox } from 'element-plus'
import PaginationBar from '../../components/PaginationBar.vue'
import TotpVerifyDialog from '../../components/TotpVerifyDialog.vue'
import {
  listMemberships,
  updateMembership,
  addMembership,
  deleteMembership,
  pageOrders,
  refundOrder,
  adjustPoints,
  getMembershipStats
} from '../../api/membership'
import { pageUsers } from '../../api/user'
import MembershipBenefitEditor from './MembershipBenefitEditor.vue'

/* ============================================================
 * 公共工具
 * ========================================================== */
function formatTime(val) {
  if (!val) return '-'
  if (Array.isArray(val)) {
    const [y, m, d, h = 0, mi = 0] = val
    const pad = (n) => String(n).padStart(2, '0')
    return `${y}-${pad(m)}-${pad(d)} ${pad(h)}:${pad(mi)}`
  }
  return String(val).replace('T', ' ')
}

const PLAN_TYPE_MAP = {
  recharge: '积分充值',
  membership: '会员订阅'
}
const STATUS_MAP = {
  pending: { label: '待支付', type: 'warning' },
  paid: { label: '已支付', type: 'success' },
  cancelled: { label: '已取消', type: 'info' },
  refunded: { label: '已退款', type: 'danger' }
}
function planTypeText(t) {
  return PLAN_TYPE_MAP[t] || t || '-'
}
function statusText(s) {
  return (STATUS_MAP[s] && STATUS_MAP[s].label) || s || '-'
}
function statusType(s) {
  return (STATUS_MAP[s] && STATUS_MAP[s].type) || 'info'
}

/* ============================================================
 * Tab 1：会员等级配置
 * ========================================================== */
const activeTab = ref('levels')
const memberships = ref([])
const configLoading = ref(false)
const configSavingId = ref(null)

async function loadMemberships() {
  configLoading.value = true
  try {
    const res = await listMemberships()
    memberships.value = (res.data || []).map((m) => ({ ...m }))
  } catch (e) {
    // ignore
  } finally {
    configLoading.value = false
  }
}

const levelMeta = {
  1: { color: '#d4a857', tag: '免费' },
  2: { color: '#b89042', tag: 'Pro' },
  3: { color: '#e0bc7a', tag: 'Pro+' },
  4: { color: '#e8cf95', tag: 'Ultra' }
}
function levelColor(level) {
  return (levelMeta[level] && levelMeta[level].color) || '#6b7280'
}
function levelTag(level) {
  return (levelMeta[level] && levelMeta[level].tag) || '自定义'
}

function parseFeatures(features) {
  if (!features) return []
  try {
    const arr = JSON.parse(features)
    return Array.isArray(arr) ? arr : []
  } catch (e) {
    return []
  }
}

async function saveMembership(m) {
  if (!m.name || !m.name.trim()) {
    ElMessage.warning('等级名称不能为空')
    return
  }
  if (m.level == null || m.level < 1) {
    ElMessage.warning('等级编号需为正整数')
    return
  }
  if (!m.monthlyCredits || m.monthlyCredits < 0) {
    ElMessage.warning('月度积分额度需为非负整数')
    return
  }
  if (m.discount == null || m.discount < 0 || m.discount > 1) {
    ElMessage.warning('折扣需在 0 ~ 1 之间')
    return
  }
  if (m.priceMonthly == null || m.priceMonthly < 0) {
    ElMessage.warning('月费需为非负数')
    return
  }
  if (m.priceYearly == null || m.priceYearly < 0) {
    ElMessage.warning('年费需为非负数')
    return
  }
  configSavingId.value = m.id
  try {
    await updateMembership(m.id, {
      level: m.level,
      name: m.name,
      description: m.description,
      monthlyCredits: m.monthlyCredits,
      discount: m.discount,
      priceMonthly: m.priceMonthly,
      priceYearly: m.priceYearly,
      sortOrder: m.sortOrder,
      enabled: m.enabled
    })
    ElMessage.success(`「${m.name}」配置已更新`)
    await loadMemberships()
  } catch (e) {
    // ignore
  } finally {
    configSavingId.value = null
  }
}

const addDialogVisible = ref(false)
const addSaving = ref(false)
const addForm = reactive({
  level: 5,
  name: '',
  description: '',
  monthlyCredits: 1000,
  discount: 0.8,
  priceMonthly: 39,
  priceYearly: 399,
  sortOrder: 5,
  enabled: 1
})

function openAddDialog() {
  const maxLevel = memberships.value.reduce((mx, m) => Math.max(mx, m.level || 0), 0)
  const maxOrder = memberships.value.reduce((mx, m) => Math.max(mx, m.sortOrder || 0), 0)
  addForm.level = maxLevel + 1
  addForm.sortOrder = maxOrder + 1
  addForm.name = ''
  addForm.description = ''
  addForm.monthlyCredits = 1000
  addForm.discount = 0.8
  addForm.priceMonthly = 39
  addForm.priceYearly = 399
  addForm.enabled = 1
  addDialogVisible.value = true
}

async function submitAdd() {
  if (!addForm.name || !addForm.name.trim()) {
    ElMessage.warning('等级名称不能为空')
    return
  }
  addSaving.value = true
  try {
    await addMembership({ ...addForm })
    ElMessage.success(`「${addForm.name}」等级已新增`)
    addDialogVisible.value = false
    await loadMemberships()
  } catch (e) {
    // ignore
  } finally {
    addSaving.value = false
  }
}

const deleteConfirmVisible = ref(false)
const deleteTarget = ref(null)

function openDeleteDialog(m) {
  if (m.level === 1) {
    ElMessage.warning('免费版等级不可删除')
    return
  }
  deleteTarget.value = m
  deleteConfirmVisible.value = true
}

async function confirmDelete() {
  if (!deleteTarget.value) return
  try {
    await deleteMembership(deleteTarget.value.id)
    ElMessage.success(`「${deleteTarget.value.name}」已删除`)
    deleteConfirmVisible.value = false
    deleteTarget.value = null
    await loadMemberships()
  } catch (e) {
    // ignore
  }
}

/* ---- 新增：主从联动面板所需的变量与方法 ---- */
const activeLevelId = ref(null)

function selectLevel(level) {
  activeLevelId.value = level.id
}

const activeLevel = computed(() => {
  return memberships.value.find((m) => m.id === activeLevelId.value) || null
})

const levelDiff = computed(() => {
  const cur = activeLevel.value
  if (!cur) return null
  const prev = memberships.value.find((m) => m.level === cur.level - 1)
  if (!prev) return null
  return {
    prevLevel: prev.level,
    creditsDiff: (cur.monthlyCredits || 0) - (prev.monthlyCredits || 0),
    discountDiff: (prev.discount || 0) - (cur.discount || 0),
    monthlyDiff: (cur.priceMonthly || 0) - (prev.priceMonthly || 0),
    yearlyDiff: (cur.priceYearly || 0) - (prev.priceYearly || 0)
  }
})

/* ============================================================
 * Tab 2：订单管理
 * ========================================================== */
const orderLoading = ref(false)
const orderList = ref([])
const orderTotal = ref(0)
const orderQuery = reactive({
  current: 1,
  size: 10,
  planType: '',
  status: '',
  userId: ''
})

async function loadOrders() {
  orderLoading.value = true
  try {
    const params = {
      current: orderQuery.current,
      size: orderQuery.size
    }
    if (orderQuery.planType) params.planType = orderQuery.planType
    if (orderQuery.status) params.status = orderQuery.status
    if (orderQuery.userId) params.userId = orderQuery.userId
    const res = await pageOrders(params)
    const page = res.data || {}
    orderList.value = page.records || []
    orderTotal.value = page.total || 0
  } catch (e) {
    // ignore
  } finally {
    orderLoading.value = false
  }
}

function onOrderSearch() {
  orderQuery.current = 1
  loadOrders()
}

function onOrderReset() {
  orderQuery.planType = ''
  orderQuery.status = ''
  orderQuery.userId = ''
  orderQuery.current = 1
  loadOrders()
}

const detailDialogVisible = ref(false)
const detailRow = ref({})

function openDetail(row) {
  detailRow.value = row
  detailDialogVisible.value = true
}

/* ============================================================
 * Tab 3：积分调整
 * ========================================================== */
const adjustSubmitting = ref(false)
const adjustForm = reactive({
  userId: null,
  amount: 100,
  remark: ''
})
const userOptions = ref([])
const userSearchLoading = ref(false)

async function searchUsers(keyword) {
  userSearchLoading.value = true
  try {
    const res = await pageUsers({ current: 1, size: 30, keyword: keyword || '' })
    const page = res.data || {}
    userOptions.value = (page.records || []).map((u) => ({
      value: u.id,
      label: `${u.username}${u.nickname ? ' / ' + u.nickname : ''}`,
      user: u
    }))
  } catch (e) {
    userOptions.value = []
  } finally {
    userSearchLoading.value = false
  }
}

/* ---- 新增：用户联动信息面板 ---- */
const selectedUser = ref(null)

function onUserChange(userId) {
  if (!userId) {
    selectedUser.value = null
    return
  }
  const opt = userOptions.value.find((u) => u.value === userId)
  selectedUser.value = opt ? opt.user : null
}

const quickAmounts = [10, 50, 100, -50, -100]

function userMembershipName(level) {
  if (level == null) return '无'
  const m = memberships.value.find((it) => it.level === level)
  return m ? m.name : `L${level}`
}

function formatPoints(p) {
  if (p == null) return '0'
  return Number(p).toLocaleString()
}

const totpDialogVisible = ref(false)
const totpAction = ref('adjust')
const refundRow = ref(null)
const refundRemark = ref('')
const refundLoading = ref(false)

async function openRefund(row) {
  try {
    const result = await ElMessageBox.prompt(
      `确认对订单「${row.orderNo}」执行退款？会员订单将回收权益，充值订单将扣回积分。`,
      '订单退款',
      {
        type: 'warning',
        inputType: 'textarea',
        inputPlaceholder: '退款备注（可选）',
        inputValue: ''
      }
    )
    refundRemark.value = ((result && result.value) || '').trim()
  } catch (e) {
    return
  }
  refundRow.value = row
  totpAction.value = 'refund'
  totpDialogVisible.value = true
}

async function doRefund(totpCode) {
  if (!refundRow.value) return
  refundLoading.value = true
  try {
    await refundOrder(refundRow.value.id, {
      remark: refundRemark.value || '管理员手动退款',
      totpCode
    })
    ElMessage.success('退款已完成')
    refundRow.value = null
    loadOrders()
    loadStats()
  } catch (e) {
    // 拦截器已提示
  } finally {
    refundLoading.value = false
  }
}

async function submitAdjust() {
  if (!adjustForm.userId) {
    ElMessage.warning('请选择用户')
    return
  }
  if (!adjustForm.amount || adjustForm.amount === 0) {
    ElMessage.warning('调整金额不能为 0')
    return
  }
  totpAction.value = 'adjust'
  totpDialogVisible.value = true
}

async function onTotpVerified(totpCode) {
  if (totpAction.value === 'refund') {
    await doRefund(totpCode)
    return
  }
  adjustSubmitting.value = true
  try {
    await adjustPoints({
      userId: adjustForm.userId,
      amount: adjustForm.amount,
      remark: adjustForm.remark,
      totpCode
    })
    ElMessage.success(adjustForm.amount > 0 ? '积分增加成功' : '积分扣减成功')
    adjustForm.userId = null
    adjustForm.amount = 100
    adjustForm.remark = ''
    userOptions.value = []
    selectedUser.value = null
  } catch (e) {
    // ignore
  } finally {
    adjustSubmitting.value = false
  }
}

/* ============================================================
 * Tab 4：会员统计
 * ========================================================== */
const statsLoading = ref(false)
const stats = ref({
  levelCounts: {},
  levelStats: [],
  totalRevenue: 0,
  paidOrderCount: 0,
  rechargeRevenue: 0,
  membershipRevenue: 0
})
const levelChartRef = ref(null)
const revenueChartRef = ref(null)
let levelChart = null
let revenueChart = null
const chartColors = ['#d4a857', '#b89042', '#e0bc7a', '#e8cf95', '#f0dfb0', '#f5e8c5']

async function loadStats() {
  statsLoading.value = true
  try {
    const res = await getMembershipStats()
    if (res.data) {
      stats.value = { ...stats.value, ...res.data }
    }
    await nextTick()
    renderLevelChart()
    renderRevenueChart()
  } catch (e) {
    // ignore
  } finally {
    statsLoading.value = false
  }
}

function renderLevelChart() {
  if (!levelChartRef.value) return
  levelChart = echarts.init(levelChartRef.value)
  const data = (stats.value.levelStats || []).map((item) => ({
    name: item.name,
    value: item.count
  }))
  levelChart.setOption({
    color: chartColors,
    title: { text: '会员等级分布', left: 'center', textStyle: { fontSize: 15, fontWeight: 600 } },
    tooltip: { trigger: 'item', formatter: '{b}: {c} 人 ({d}%)' },
    legend: { bottom: 0, type: 'scroll' },
    series: [
      {
        name: '会员等级',
        type: 'pie',
        radius: ['40%', '68%'],
        center: ['50%', '48%'],
        avoidLabelOverlap: true,
        itemStyle: { borderRadius: 6, borderColor: '#fff', borderWidth: 2 },
        label: { show: true, formatter: '{b}: {c}' },
        labelLine: { show: true },
        data
      }
    ]
  })
}

function renderRevenueChart() {
  if (!revenueChartRef.value) return
  revenueChart = echarts.init(revenueChartRef.value)
  revenueChart.setOption({
    color: ['#d4a857', '#b89042'],
    title: { text: '收入构成', left: 'center', textStyle: { fontSize: 15, fontWeight: 600 } },
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, formatter: '{b}: ¥{c}' },
    grid: { left: '3%', right: '4%', bottom: '10%', top: '22%', containLabel: true },
    xAxis: { type: 'category', data: ['积分充值', '会员订阅'] },
    yAxis: { type: 'value', axisLabel: { formatter: '¥{value}' } },
    series: [
      {
        type: 'bar',
        barWidth: '46%',
        itemStyle: { borderRadius: [6, 6, 0, 0] },
        label: { show: true, position: 'top', formatter: (p) => '¥' + p.value },
        data: [
          { value: stats.value.rechargeRevenue || 0, itemStyle: { color: '#d4a857' } },
          { value: stats.value.membershipRevenue || 0, itemStyle: { color: '#b89042' } }
        ]
      }
    ]
  })
}

function handleResize() {
  levelChart && levelChart.resize()
  revenueChart && revenueChart.resize()
}

function onTabChange(name) {
  if (name === 'stats') {
    loadStats()
  }
}

const statsCards = computed(() => [
  {
    key: 'paidOrderCount',
    label: '已支付订单数',
    value: stats.value.paidOrderCount || 0,
    icon: 'Document',
    color: '#d4a857'
  },
  {
    key: 'totalRevenue',
    label: '总收入(元)',
    value: (stats.value.totalRevenue || 0).toFixed(2),
    icon: 'Coin',
    color: '#b89042'
  },
  {
    key: 'rechargeRevenue',
    label: '充值收入(元)',
    value: (stats.value.rechargeRevenue || 0).toFixed(2),
    icon: 'Wallet',
    color: '#e0bc7a'
  },
  {
    key: 'membershipRevenue',
    label: '会员收入(元)',
    value: (stats.value.membershipRevenue || 0).toFixed(2),
    icon: 'GoldMedal',
    color: '#e8cf95'
  }
])

onMounted(() => {
  loadMemberships().then(() => {
    if (memberships.value.length) {
      activeLevelId.value = memberships.value[0].id
    }
  })
  loadOrders()
  loadStats() // 新增：加载统计数据供 KPI 条显示
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  levelChart && levelChart.dispose()
  revenueChart && revenueChart.dispose()
})
</script>

<template>
  <div class="membership-page std-page">
    <header class="std-page-head">
      <div class="std-page-head-left">
        <span class="std-page-eyebrow">Membership System</span>
        <h1 class="std-page-title">会员管理</h1>
        <p class="std-page-lede">配置会员等级、权益与定价，管理订阅订单与积分调整</p>
      </div>
      <div class="std-page-head-right">
        <div class="membership-stats">
          <div class="membership-stat">
            <span class="membership-stat-value">{{ memberships.length }}</span>
            <span class="membership-stat-label">会员等级</span>
          </div>
          <div class="membership-stat">
            <span class="membership-stat-value">{{ orderTotal }}</span>
            <span class="membership-stat-label">订单总数</span>
          </div>
          <div class="membership-stat">
            <span class="membership-stat-value"
              >¥{{ Number(stats.totalRevenue || 0).toFixed(2) }}</span
            >
            <span class="membership-stat-label">总收入</span>
          </div>
        </div>
      </div>
    </header>

    <div class="std-page-body">
      <el-tabs v-model="activeTab" class="membership-tabs" @tab-change="onTabChange">
        <el-tab-pane name="levels">
          <template #label>
            <span class="membership-tab-label">
              <span class="membership-tab-num">01</span>
              <span class="membership-tab-text">等级配置</span>
            </span>
          </template>
          <div v-loading="configLoading" class="membership-tab-content">
            <div class="membership-level-layout">
              <div class="membership-level-header">
                <div>
                  <h2 class="membership-section-title">会员等级</h2>
                  <p class="membership-section-desc">配置各等级的名称、价格、积分与权益</p>
                </div>
                <el-button type="primary" @click="openAddDialog">
                  <el-icon><Plus /></el-icon>
                  <span>新增等级</span>
                </el-button>
              </div>

              <div v-if="memberships.length" class="membership-level-master-detail">
                <aside class="membership-level-list">
                  <div class="membership-level-list-head">
                    <span class="membership-level-list-title">全部等级</span>
                    <span class="membership-level-list-count">{{ memberships.length }} 个</span>
                  </div>
                  <button
                    v-for="m in memberships"
                    :key="m.id"
                    type="button"
                    class="membership-level-item"
                    :class="{ active: activeLevelId === m.id }"
                    @click="selectLevel(m)"
                  >
                    <div class="membership-level-item-badge">L{{ m.level }}</div>
                    <div class="membership-level-item-info">
                      <div class="membership-level-item-name">{{ m.name }}</div>
                      <div class="membership-level-item-meta">
                        <span>¥{{ m.priceMonthly }}/月</span>
                        <span class="membership-level-item-dot">·</span>
                        <span>{{ m.monthlyCredits }} 积分</span>
                      </div>
                    </div>
                    <div class="membership-level-item-arrow">→</div>
                  </button>

                  <div v-if="levelDiff" class="membership-level-diff">
                    <div class="membership-level-diff-title">相比 L{{ levelDiff.prevLevel }}</div>
                    <div class="membership-level-diff-row">
                      <span>月度积分</span>
                      <span :class="{ 'diff-minus': levelDiff.creditsDiff < 0 }"
                        >{{ levelDiff.creditsDiff >= 0 ? '+' : ''
                        }}{{ levelDiff.creditsDiff }}</span
                      >
                    </div>
                    <div class="membership-level-diff-row">
                      <span>折扣</span>
                      <span :class="{ 'diff-minus': levelDiff.discountDiff < 0 }"
                        >{{ levelDiff.discountDiff >= 0 ? '-' : '+'
                        }}{{ Math.abs(levelDiff.discountDiff).toFixed(2) }}</span
                      >
                    </div>
                    <div class="membership-level-diff-row">
                      <span>月费</span>
                      <span :class="{ 'diff-minus': levelDiff.monthlyDiff < 0 }"
                        >{{ levelDiff.monthlyDiff >= 0 ? '+' : '' }}¥{{
                          levelDiff.monthlyDiff.toFixed(2)
                        }}</span
                      >
                    </div>
                    <div class="membership-level-diff-row">
                      <span>年费</span>
                      <span :class="{ 'diff-minus': levelDiff.yearlyDiff < 0 }"
                        >{{ levelDiff.yearlyDiff >= 0 ? '+' : '' }}¥{{
                          levelDiff.yearlyDiff.toFixed(2)
                        }}</span
                      >
                    </div>
                  </div>
                </aside>

                <section v-if="activeLevel" class="membership-level-detail">
                  <header class="membership-level-detail-head">
                    <div class="membership-level-detail-title">
                      <span class="membership-level-detail-badge">L{{ activeLevel.level }}</span>
                      <div>
                        <h2 class="membership-level-detail-name">{{ activeLevel.name }}</h2>
                        <p class="membership-level-detail-sub">
                          {{ levelTag(activeLevel.level) }} ·
                          {{ activeLevel.enabled ? '已启用' : '已禁用' }}
                        </p>
                      </div>
                    </div>
                    <div class="membership-level-detail-actions">
                      <el-button
                        v-if="activeLevel.level !== 1"
                        type="danger"
                        text
                        @click="openDeleteDialog(activeLevel)"
                        >删除等级</el-button
                      >
                    </div>
                  </header>

                  <div class="membership-level-detail-grid">
                    <div class="membership-level-detail-col">
                      <div class="membership-level-detail-group">
                        <h3 class="membership-level-detail-group-title">基础信息</h3>
                        <el-form
                          :model="activeLevel"
                          label-width="100px"
                          class="membership-level-form"
                          size="default"
                        >
                          <el-form-item label="等级编号">
                            <el-input-number
                              v-model="activeLevel.level"
                              :min="1"
                              :step="1"
                              controls-position="right"
                            />
                          </el-form-item>
                          <el-form-item label="等级名称">
                            <el-input
                              v-model="activeLevel.name"
                              placeholder="如 Pro / 企业版"
                              maxlength="32"
                              show-word-limit
                            />
                          </el-form-item>
                          <el-form-item label="等级描述">
                            <el-input
                              v-model="activeLevel.description"
                              type="textarea"
                              :rows="2"
                              placeholder="等级卖点描述（可选）"
                              maxlength="200"
                              show-word-limit
                            />
                          </el-form-item>
                          <el-form-item label="排序">
                            <el-input-number
                              v-model="activeLevel.sortOrder"
                              :min="1"
                              :step="1"
                              controls-position="right"
                            />
                          </el-form-item>
                        </el-form>
                      </div>
                    </div>
                    <div class="membership-level-detail-col">
                      <div class="membership-level-detail-group">
                        <h3 class="membership-level-detail-group-title">价格与权益</h3>
                        <el-form
                          :model="activeLevel"
                          label-width="100px"
                          class="membership-level-form"
                          size="default"
                        >
                          <el-form-item label="月度积分">
                            <el-input-number
                              v-model="activeLevel.monthlyCredits"
                              :min="0"
                              :step="100"
                              controls-position="right"
                            />
                          </el-form-item>
                          <el-form-item label="消耗折扣">
                            <el-input-number
                              v-model="activeLevel.discount"
                              :min="0"
                              :max="1"
                              :step="0.1"
                              :precision="2"
                              controls-position="right"
                            />
                          </el-form-item>
                          <el-form-item label="月费">
                            <el-input-number
                              v-model="activeLevel.priceMonthly"
                              :min="0"
                              :step="1"
                              :precision="2"
                              controls-position="right"
                            />
                          </el-form-item>
                          <el-form-item label="年费">
                            <el-input-number
                              v-model="activeLevel.priceYearly"
                              :min="0"
                              :step="1"
                              :precision="2"
                              controls-position="right"
                            />
                          </el-form-item>
                        </el-form>
                      </div>
                    </div>
                  </div>

                  <footer class="membership-level-detail-foot">
                    <div class="membership-level-foot-left">
                      <div class="membership-level-switch">
                        <span class="membership-level-switch-label">启用等级</span>
                        <el-switch
                          v-model="activeLevel.enabled"
                          :active-value="1"
                          :inactive-value="0"
                          size="default"
                        />
                      </div>
                    </div>
                    <el-button
                      type="primary"
                      size="large"
                      :loading="configSavingId === activeLevel.id"
                      @click="saveMembership(activeLevel)"
                      >保存配置</el-button
                    >
                  </footer>
                </section>
              </div>

              <div v-else-if="!configLoading" class="std-empty">
                <div class="std-empty-desc">暂无等级配置</div>
              </div>
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane name="orders">
          <template #label>
            <span class="membership-tab-label">
              <span class="membership-tab-num">02</span>
              <span class="membership-tab-text">订单管理</span>
            </span>
          </template>
          <div class="membership-tab-content">
            <div class="std-filter-bar">
              <div class="std-filter-bar-fields">
                <el-input
                  v-model="orderQuery.userId"
                  placeholder="用户 ID"
                  clearable
                  style="width: 200px"
                  @keyup.enter="onOrderSearch"
                />
                <el-select
                  v-model="orderQuery.planType"
                  placeholder="全部类型"
                  clearable
                  style="width: 140px"
                >
                  <el-option value="recharge" label="积分充值" />
                  <el-option value="membership" label="会员订阅" />
                </el-select>
                <el-select
                  v-model="orderQuery.status"
                  placeholder="全部状态"
                  clearable
                  style="width: 140px"
                >
                  <el-option value="pending" label="待支付" />
                  <el-option value="paid" label="已支付" />
                  <el-option value="cancelled" label="已取消" />
                  <el-option value="refunded" label="已退款" />
                </el-select>
                <el-button type="primary" @click="onOrderSearch">查询</el-button>
                <el-button @click="onOrderReset">重置</el-button>
              </div>
              <div class="std-filter-bar-actions">
                <span class="std-meta-item"
                  >共 <b>{{ orderTotal }}</b> 条订单</span
                >
              </div>
            </div>

            <div class="std-table-card">
              <div class="std-table-head">
                <div class="std-table-head-left">
                  <h3 class="std-table-title">订单列表</h3>
                  <span class="std-table-count">共 {{ orderTotal }} 条</span>
                </div>
              </div>
              <el-table v-loading="orderLoading" :data="orderList" style="width: 100%">
                <el-table-column
                  prop="orderNo"
                  label="订单号"
                  min-width="200"
                  show-overflow-tooltip
                />
                <el-table-column prop="userId" label="用户ID" min-width="120" align="center">
                  <template #default="{ row }">
                    <span class="id-text">{{ row.userId }}</span>
                  </template>
                </el-table-column>
                <el-table-column label="类型" width="110" align="center">
                  <template #default="{ row }">{{ planTypeText(row.planType) }}</template>
                </el-table-column>
                <el-table-column label="金额" width="120" align="center">
                  <template #default="{ row }">
                    <span style="font-weight: 600">¥{{ Number(row.amount || 0).toFixed(2) }}</span>
                  </template>
                </el-table-column>
                <el-table-column label="状态" width="120" align="center">
                  <template #default="{ row }">
                    <span class="membership-status">
                      <span class="membership-status-dot" :class="`status-${row.status}`"></span>
                      <span class="membership-status-text">{{ statusText(row.status) }}</span>
                    </span>
                  </template>
                </el-table-column>
                <el-table-column label="时间" width="170">
                  <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
                </el-table-column>
                <el-table-column label="操作" width="130" fixed="right" align="center">
                  <template #default="{ row }">
                    <button class="std-action-btn" title="查看详情" @click="openDetail(row)">
                      <el-icon><Eye /></el-icon>
                    </button>
                    <button
                      v-if="row.status === 'paid'"
                      class="std-action-btn"
                      title="退款"
                      :disabled="refundLoading"
                      @click="openRefund(row)"
                    >
                      <el-icon><RefreshLeft /></el-icon>
                    </button>
                  </template>
                </el-table-column>
              </el-table>
              <div class="std-table-foot">
                <PaginationBar
                  v-model:current="orderQuery.current"
                  v-model:size="orderQuery.size"
                  :total="orderTotal"
                  :page-sizes="[10, 20, 50]"
                  @change="loadOrders"
                />
              </div>
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane name="adjust">
          <template #label>
            <span class="membership-tab-label">
              <span class="membership-tab-num">03</span>
              <span class="membership-tab-text">积分调整</span>
            </span>
          </template>
          <div class="membership-tab-content">
            <div class="membership-adjust-layout">
              <div class="std-section">
                <div class="std-section-head">
                  <span class="std-section-num">I</span>
                  <h2 class="std-section-title">调整积分</h2>
                </div>
                <div class="std-section-body">
                  <el-form :model="adjustForm" label-width="90px" size="default">
                    <el-form-item label="选择用户" required>
                      <el-select
                        v-model="adjustForm.userId"
                        filterable
                        remote
                        reserve-keyword
                        clearable
                        placeholder="输入用户名 / 昵称搜索"
                        :remote-method="searchUsers"
                        :loading="userSearchLoading"
                        style="width: 100%"
                        @change="onUserChange"
                      >
                        <el-option
                          v-for="u in userOptions"
                          :key="u.value"
                          :value="u.value"
                          :label="u.label"
                        />
                      </el-select>
                    </el-form-item>
                    <el-form-item label="调整金额" required>
                      <el-input-number
                        v-model="adjustForm.amount"
                        :step="100"
                        controls-position="right"
                        style="width: 100%"
                      />
                      <div class="membership-quick-amounts">
                        <button
                          v-for="amt in quickAmounts"
                          :key="amt"
                          type="button"
                          class="membership-quick-btn"
                          :class="{ 'is-minus': amt < 0 }"
                          @click="adjustForm.amount = amt"
                        >
                          {{ amt > 0 ? '+' + amt : amt }}
                        </button>
                      </div>
                      <div class="membership-form-tip">
                        正数 = 增加积分，负数 = 扣减积分（不可为 0）
                      </div>
                    </el-form-item>
                    <el-form-item label="备注">
                      <el-input
                        v-model="adjustForm.remark"
                        type="textarea"
                        :rows="3"
                        placeholder="请输入调整原因（可选）"
                        maxlength="200"
                        show-word-limit
                      />
                    </el-form-item>
                    <el-form-item>
                      <el-button
                        type="primary"
                        size="large"
                        :loading="adjustSubmitting"
                        @click="submitAdjust"
                        >提交调整</el-button
                      >
                    </el-form-item>
                  </el-form>
                </div>
              </div>

              <div class="std-section">
                <div class="std-section-head">
                  <span class="std-section-num">II</span>
                  <h2 class="std-section-title">用户信息</h2>
                  <span
                    v-if="adjustForm.amount"
                    class="std-section-sub"
                    :class="{ 'is-plus': adjustForm.amount > 0, 'is-minus': adjustForm.amount < 0 }"
                  >
                    预计{{ adjustForm.amount > 0 ? '增加' : '扣减' }}
                    {{ Math.abs(adjustForm.amount) }} 积分
                  </span>
                </div>
                <div class="std-section-body">
                  <div v-if="!selectedUser" class="std-empty">
                    <div class="std-empty-icon">
                      <el-icon><User /></el-icon>
                    </div>
                    <div class="std-empty-title">请先选择用户</div>
                    <div class="std-empty-desc">在左侧搜索并选择用户后，将显示用户的详细信息</div>
                  </div>
                  <dl v-else class="membership-info-list">
                    <div class="membership-info-row">
                      <dt>用户名</dt>
                      <dd>{{ selectedUser.username }}</dd>
                    </div>
                    <div class="membership-info-row">
                      <dt>昵称</dt>
                      <dd>{{ selectedUser.nickname || '-' }}</dd>
                    </div>
                    <div class="membership-info-row">
                      <dt>会员等级</dt>
                      <dd>{{ userMembershipName(selectedUser.membershipLevel) }}</dd>
                    </div>
                    <div class="membership-info-row membership-info-row-accent">
                      <dt>当前积分</dt>
                      <dd>{{ formatPoints(selectedUser.points) }}</dd>
                    </div>
                    <div class="membership-info-row">
                      <dt>调整后</dt>
                      <dd v-if="adjustForm.amount">
                        {{ formatPoints(Number(selectedUser.points) + Number(adjustForm.amount)) }}
                      </dd>
                      <dd v-else>-</dd>
                    </div>
                    <div class="membership-info-row">
                      <dt>注册时间</dt>
                      <dd>{{ formatTime(selectedUser.createTime) }}</dd>
                    </div>
                  </dl>
                </div>
              </div>
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane name="stats">
          <template #label>
            <span class="membership-tab-label">
              <span class="membership-tab-num">04</span>
              <span class="membership-tab-text">统计</span>
            </span>
          </template>
          <div v-loading="statsLoading" class="membership-tab-content">
            <div class="std-stats-grid">
              <div v-for="card in statsCards" :key="card.key" class="std-stat-card">
                <span class="std-stat-label">{{ card.label }}</span>
                <span class="std-stat-value">{{ card.value }}</span>
                <span class="std-stat-caption">{{ card.key }}</span>
              </div>
            </div>

            <div class="membership-charts-row">
              <div class="membership-chart-card">
                <div class="membership-chart-head">
                  <h3 class="membership-chart-title">会员等级分布</h3>
                  <span class="membership-chart-sub">Level Distribution</span>
                </div>
                <div ref="levelChartRef" class="membership-chart-box"></div>
              </div>
              <div class="membership-chart-card">
                <div class="membership-chart-head">
                  <h3 class="membership-chart-title">收入构成</h3>
                  <span class="membership-chart-sub">Revenue Breakdown</span>
                </div>
                <div ref="revenueChartRef" class="membership-chart-box"></div>
              </div>
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane name="benefit">
          <template #label>
            <span class="membership-tab-label">
              <span class="membership-tab-num">05</span>
              <span class="membership-tab-text">权益配置</span>
            </span>
          </template>
          <div class="membership-tab-content">
            <MembershipBenefitEditor />
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog
      v-model="addDialogVisible"
      title="新增会员等级"
      width="640px"
      class="std-dialog"
      destroy-on-close
    >
      <el-form :model="addForm" label-width="100px" class="std-form">
        <el-form-item label="等级编号" required>
          <el-input-number v-model="addForm.level" :min="1" :step="1" controls-position="right" />
        </el-form-item>
        <el-form-item label="等级名称" required>
          <el-input
            v-model="addForm.name"
            placeholder="如 Pro / 企业版"
            maxlength="32"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="等级描述">
          <el-input
            v-model="addForm.description"
            type="textarea"
            :rows="2"
            placeholder="等级卖点描述（可选）"
            maxlength="200"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number
            v-model="addForm.sortOrder"
            :min="1"
            :step="1"
            controls-position="right"
          />
        </el-form-item>
        <el-form-item label="月度积分">
          <el-input-number
            v-model="addForm.monthlyCredits"
            :min="0"
            :step="100"
            controls-position="right"
          />
        </el-form-item>
        <el-form-item label="消耗折扣">
          <el-input-number
            v-model="addForm.discount"
            :min="0"
            :max="1"
            :step="0.1"
            :precision="2"
            controls-position="right"
          />
        </el-form-item>
        <el-form-item label="月费">
          <el-input-number
            v-model="addForm.priceMonthly"
            :min="0"
            :step="1"
            :precision="2"
            controls-position="right"
          />
        </el-form-item>
        <el-form-item label="年费">
          <el-input-number
            v-model="addForm.priceYearly"
            :min="0"
            :step="1"
            :precision="2"
            controls-position="right"
          />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="addForm.enabled" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="addSaving" @click="submitAdd">确认新增</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="deleteConfirmVisible"
      title="确认删除等级"
      width="480px"
      class="std-dialog"
      destroy-on-close
    >
      <p v-if="deleteTarget">
        确定要删除「<strong>{{ deleteTarget.name }}</strong
        >」等级吗？此操作不可恢复，已订阅该等级的用户不受影响，但后续无法再订阅。
      </p>
      <template #footer>
        <el-button @click="deleteConfirmVisible = false">取消</el-button>
        <el-button type="danger" @click="confirmDelete">确认删除</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="detailDialogVisible"
      title="订单详情"
      width="640px"
      class="std-dialog"
      destroy-on-close
    >
      <el-descriptions :column="2" border>
        <el-descriptions-item label="订单号" :span="2">{{
          detailRow.orderNo
        }}</el-descriptions-item>
        <el-descriptions-item label="用户ID">
          <span class="id-text">{{ detailRow.userId }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="套餐类型">{{
          planTypeText(detailRow.planType)
        }}</el-descriptions-item>
        <el-descriptions-item label="套餐名称" :span="2">{{
          detailRow.planName
        }}</el-descriptions-item>
        <el-descriptions-item label="积分数量">{{ detailRow.credits }}</el-descriptions-item>
        <el-descriptions-item label="支付金额"
          >¥{{ Number(detailRow.amount || 0).toFixed(2) }}</el-descriptions-item
        >
        <el-descriptions-item label="支付方式">{{
          detailRow.payMethod || '-'
        }}</el-descriptions-item>
        <el-descriptions-item label="订单状态">
          <span class="membership-status">
            <span class="membership-status-dot" :class="`status-${detailRow.status}`"></span>
            <span class="membership-status-text">{{ statusText(detailRow.status) }}</span>
          </span>
        </el-descriptions-item>
        <el-descriptions-item label="支付时间">{{
          formatTime(detailRow.paidAt)
        }}</el-descriptions-item>
        <el-descriptions-item label="到期时间">{{
          formatTime(detailRow.expireAt)
        }}</el-descriptions-item>
        <el-descriptions-item label="创建时间" :span="2">{{
          formatTime(detailRow.createTime)
        }}</el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button @click="detailDialogVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <TotpVerifyDialog v-model:visible="totpDialogVisible" @verified="onTotpVerified" />
  </div>
</template>

<style scoped>
.membership-page {
  padding: 32px 8px 80px;
}

/* ============================================================
 * Page Header Stats (页头右侧统计)
 * ========================================================== */
.membership-stats {
  display: flex;
  align-items: center;
  gap: 24px;
}

.membership-stat {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
}

.membership-stat-value {
  font-family: var(--ds-font-display);
  font-size: 22px;
  font-weight: 700;
  color: var(--ds-primary);
  line-height: 1.1;
  font-variant-numeric: tabular-nums;
}

.membership-stat-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  letter-spacing: 0.05em;
  text-transform: none;
}

/* ============================================================
 * Tabs
 * ========================================================== */
.membership-tabs :deep(.el-tabs__header) {
  margin: 0 0 24px 0;
}

.membership-tabs :deep(.el-tabs__item) {
  font-family: var(--ds-font-body);
  font-size: 14px;
  font-weight: 600;
  height: 44px;
  line-height: 44px;
  color: var(--ds-text-tertiary);
}

.membership-tabs :deep(.el-tabs__item.is-active) {
  color: var(--ds-text);
  font-weight: 700;
}

.membership-tabs :deep(.el-tabs__active-bar) {
  background-color: var(--ds-primary);
  height: 2px;
}

.membership-tab-label {
  display: inline-flex;
  align-items: baseline;
  gap: 8px;
}

.membership-tab-num {
  font-family: var(--ds-font-display);
  font-size: 12px;
  font-weight: 700;
  color: var(--ds-primary);
  opacity: 0.7;
  font-style: normal;
}

.membership-tabs :deep(.el-tabs__item.is-active) .membership-tab-num {
  opacity: 1;
}

.membership-tab-text {
  font-size: 14px;
  font-weight: 500;
}

.membership-tab-content {
  padding: 4px 0;
}

/* ============================================================
 * Tab 1: Level Master-Detail Layout
 * ========================================================== */
.membership-level-layout {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.membership-level-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.membership-section-title {
  font-family: var(--ds-font-display);
  font-size: 20px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 4px 0;
  line-height: 1.2;
}

.membership-section-desc {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
}

.membership-level-master-detail {
  display: flex;
  gap: 0;
  align-items: stretch;
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
  overflow: hidden;
  min-height: 560px;
}

/* Left list */
.membership-level-list {
  width: 280px;
  flex-shrink: 0;
  border-right: 1px solid var(--ds-border-light);
  display: flex;
  flex-direction: column;
  background: var(--ds-bg);
}

.membership-level-list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 20px 14px;
  border-bottom: 1px solid var(--ds-border-light);
}

.membership-level-list-title {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.14em;
  text-transform: none;
  color: var(--ds-text-tertiary);
}

.membership-level-list-count {
  font-family: var(--ds-font-display);
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-primary);
}

.membership-level-item {
  appearance: none;
  border: none;
  background: transparent;
  text-align: left;
  cursor: pointer;
  padding: 16px 20px;
  display: flex;
  align-items: center;
  gap: 12px;
  position: relative;
  transition: var(--ds-transition);
  min-height: 72px;
  font-family: inherit;
  border-bottom: 1px solid var(--ds-border-light);
}

.membership-level-item:hover {
  background: var(--ds-bg-sidebar-hover);
}

.membership-level-item.active {
  background: var(--ds-bg-elevated);
}

.membership-level-item.active::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 3px;
  background: var(--ds-primary);
}

.membership-level-item-badge {
  width: 38px;
  height: 38px;
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius-sm);
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: var(--ds-font-display);
  font-size: 14px;
  font-weight: 700;
  flex-shrink: 0;
  background: var(--ds-bg-elevated);
  color: var(--ds-text-tertiary);
  transition: var(--ds-transition);
}

.membership-level-item.active .membership-level-item-badge {
  border-color: var(--ds-primary);
  background: var(--ds-primary);
  color: #fff;
}

.membership-level-item-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.membership-level-item-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  line-height: 1.3;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.membership-level-item-meta {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  display: flex;
  align-items: center;
  gap: 5px;
  line-height: 1.3;
}

.membership-level-item-dot {
  opacity: 0.5;
}

.membership-level-item-arrow {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  opacity: 0;
  transition: var(--ds-transition);
  flex-shrink: 0;
}

.membership-level-item.active .membership-level-item-arrow,
.membership-level-item:hover .membership-level-item-arrow {
  opacity: 1;
  color: var(--ds-primary);
  transform: translateX(2px);
}

.membership-level-diff {
  margin-top: auto;
  padding: 16px 20px;
  background: var(--ds-bg-elevated);
  border-top: 1px solid var(--ds-border-light);
}

.membership-level-diff-title {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.12em;
  text-transform: none;
  color: var(--ds-text-tertiary);
  margin-bottom: 10px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--ds-border-light);
}

.membership-level-diff-row {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  font-size: 13px;
  padding: 5px 0;
}

.membership-level-diff-row span:first-child {
  color: var(--ds-text-secondary);
}

.membership-level-diff-row span:last-child {
  font-family: var(--ds-font-display);
  color: var(--ds-primary);
  font-weight: 600;
  font-size: 14px;
}

.diff-minus {
  color: var(--ds-text-tertiary) !important;
}

/* Right detail */
.membership-level-detail {
  flex: 1;
  min-width: 0;
  background: var(--ds-bg-elevated);
  padding: 28px 32px;
  display: flex;
  flex-direction: column;
}

.membership-level-detail-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 28px;
  padding-bottom: 20px;
  border-bottom: 1px solid var(--ds-border);
  position: relative;
}

.membership-level-detail-head::after {
  content: '';
  position: absolute;
  bottom: -2px;
  left: 0;
  width: 36px;
  height: 3px;
  background: var(--ds-primary);
}

.membership-level-detail-title {
  display: flex;
  align-items: center;
  gap: 16px;
  min-width: 0;
}

.membership-level-detail-badge {
  font-family: var(--ds-font-display);
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-primary);
  line-height: 1;
  font-style: normal;
  flex-shrink: 0;
}

.membership-level-detail-name {
  font-family: var(--ds-font-display);
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 4px 0;
  line-height: 1.1;
  letter-spacing: -0.01em;
}

.membership-level-detail-sub {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
}

.membership-level-detail-actions {
  flex-shrink: 0;
}

.membership-level-detail-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 32px;
  flex: 1;
}

.membership-level-detail-col {
  display: flex;
  flex-direction: column;
}

.membership-level-detail-group {
  display: flex;
  flex-direction: column;
}

.membership-level-detail-group-title {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.14em;
  text-transform: none;
  color: var(--ds-text-tertiary);
  margin: 0 0 16px 0;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--ds-border-light);
}

.membership-level-form :deep(.el-form-item) {
  margin-bottom: 16px;
}

.membership-level-form :deep(.el-form-item:last-child) {
  margin-bottom: 0;
}

.membership-level-detail-foot {
  margin-top: 24px;
  padding-top: 18px;
  border-top: 1px solid var(--ds-border-light);
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.membership-level-foot-left {
  display: flex;
  align-items: center;
  gap: 16px;
}

.membership-level-switch {
  display: flex;
  align-items: center;
  gap: 10px;
}

.membership-level-switch-label {
  font-size: 13px;
  color: var(--ds-text-secondary);
}

/* ============================================================
 * Tab 2: Order status indicator
 * ========================================================== */
.membership-status {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.membership-status-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
  background: var(--ds-text-tertiary);
}

.membership-status-dot.status-pending {
  background: var(--ds-warning);
}

.membership-status-dot.status-paid {
  background: var(--ds-success);
}

.membership-status-dot.status-cancelled {
  background: var(--ds-text-tertiary);
}

.membership-status-dot.status-refunded {
  background: var(--ds-danger);
}

.membership-status-text {
  font-size: 12px;
  color: var(--ds-text-secondary);
}

/* ============================================================
 * Tab 3: Adjust Points Layout
 * ========================================================== */
.membership-adjust-layout {
  display: flex;
  gap: 24px;
  align-items: stretch;
}

.membership-quick-amounts {
  display: flex;
  gap: 8px;
  margin-top: 10px;
  flex-wrap: wrap;
}

.membership-quick-btn {
  appearance: none;
  border: 1px solid var(--ds-border);
  background: var(--ds-bg-elevated);
  font-family: var(--ds-font-display);
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  padding: 6px 14px;
  border-radius: var(--ds-radius-sm);
  cursor: pointer;
  transition: var(--ds-transition);
  min-width: 52px;
}

.membership-quick-btn:hover {
  border-color: var(--ds-primary);
  color: var(--ds-primary);
  background: var(--ds-bg-sidebar-hover);
}

.membership-quick-btn.is-minus {
  color: var(--ds-text-tertiary);
}

.membership-quick-btn.is-minus:hover {
  border-color: var(--ds-danger);
  color: var(--ds-danger);
  background: rgba(192, 74, 58, 0.08);
}

.membership-form-tip {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  margin-top: 8px;
  line-height: 1.6;
}

.membership-info-list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.membership-info-row {
  display: flex;
  align-items: baseline;
  padding: 12px 0;
  border-bottom: 1px solid var(--ds-border-light);
}

.membership-info-row:last-child {
  border-bottom: none;
}

.membership-info-row dt {
  font-size: 12px;
  font-weight: 500;
  color: var(--ds-text-tertiary);
  width: 90px;
  flex-shrink: 0;
}

.membership-info-row dd {
  margin: 0;
  font-size: 14px;
  color: var(--ds-text);
  font-weight: 500;
  flex: 1;
  min-width: 0;
  word-break: break-word;
}

.membership-info-row-accent dd {
  font-family: var(--ds-font-display);
  color: var(--ds-primary);
  font-weight: 700;
  font-size: 18px;
}

/* ============================================================
 * Tab 4: Stats Charts
 * ============================================================ */
.membership-charts-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
  margin-top: 20px;
}

.membership-chart-card {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
  padding: 20px 24px;
  display: flex;
  flex-direction: column;
}

.membership-chart-head {
  margin-bottom: 12px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--ds-border-light);
  display: flex;
  align-items: baseline;
  justify-content: space-between;
}

.membership-chart-title {
  font-family: var(--ds-font-display);
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text);
  margin: 0;
}

.membership-chart-sub {
  font-size: 10px;
  letter-spacing: 0.15em;
  text-transform: none;
  color: var(--ds-text-tertiary);
}

.membership-chart-box {
  width: 100%;
  height: 320px;
  flex: 1;
}

/* ============================================================
 * Responsive
 * ========================================================== */
@media (max-width: 1200px) {
  .membership-level-detail-grid {
    grid-template-columns: 1fr;
    gap: 24px;
  }

  .membership-charts-row {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 768px) {
  .membership-stats {
    gap: 16px;
  }

  .membership-stat-value {
    font-size: 18px;
  }

  .membership-level-master-detail {
    flex-direction: column;
    min-height: auto;
  }

  .membership-level-list {
    width: 100%;
    border-right: none;
    border-bottom: 1px solid var(--ds-border);
  }

  .membership-level-detail {
    padding: 20px 16px;
  }

  .membership-adjust-layout {
    flex-direction: column;
  }

  .membership-level-detail-grid {
    gap: 20px;
  }
}
</style>
