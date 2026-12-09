<script setup>
import { onMounted, ref, reactive, computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft, User } from '@element-plus/icons-vue'
import {
  getUserById,
  getUserPoints,
  pagePointsLog,
  updateUserStatus,
  rechargePoints,
  getUserLoginLogs,
  getUserTimeline
} from '../api/user'
import { pageOrders, listMemberships, upgradeMembership } from '../api/membership'
import {
  listUserSidePermissions,
  getUserPermissions,
  grantUserPermissions
} from '../api/permission'
import { pageTasks } from '../api/task'
import { pageKbDocuments } from '../api/kb'
import TotpVerifyDialog from '../components/TotpVerifyDialog.vue'
import PaginationBar from '../components/PaginationBar.vue'

const route = useRoute()
const router = useRouter()
const userId = computed(() => route.params.id)

const activeTab = ref('info')
const loading = ref(false)
const userInfo = ref(null)
const pointsBalance = ref(null)

const tabs = [
  { name: 'info', label: '基本信息' },
  { name: 'orders', label: '会员订单' },
  { name: 'tasks', label: '用户任务' },
  { name: 'kb', label: '知识库' },
  { name: 'permissions', label: '功能权限' },
  { name: 'logs', label: '积分流水' },
  { name: 'loginLogs', label: '登录记录' },
  { name: 'timeline', label: '操作时间线' }
]

const loadedTabs = ref(new Set())

// 会员等级名称从配置动态读取，避免新增档位后显示“未知”
const memberships = ref([])

async function loadMemberships() {
  try {
    const res = await listMemberships()
    memberships.value = res.data || []
  } catch (e) {
    memberships.value = []
  }
}

function levelText(level) {
  if (level === null || level === undefined) return '免费'
  const item = memberships.value.find((m) => m.level === level)
  return item ? item.name : `等级${level}`
}

function levelTagType(level) {
  if (!level || level === 1) return 'info'
  if (level === 2) return ''
  if (level === 3) return 'warning'
  return 'success'
}

function statusText(status) {
  return Number(status) === 1 ? '启用' : '禁用'
}

function statusType(status) {
  return Number(status) === 1 ? 'success' : 'danger'
}

function formatTime(val) {
  if (!val) return '-'
  if (Array.isArray(val)) {
    const [y, m, d, h = 0, mi = 0] = val
    const pad = (n) => String(n).padStart(2, '0')
    return `${y}-${pad(m)}-${pad(d)} ${pad(h)}:${pad(mi)}`
  }
  return String(val).replace('T', ' ')
}

async function loadUserInfo() {
  loading.value = true
  try {
    const userRes = await getUserById(userId.value)
    userInfo.value = userRes.data || null
    try {
      const pointsRes = await getUserPoints(userId.value)
      pointsBalance.value = pointsRes.data
    } catch (e) {
      pointsBalance.value = null
    }
  } catch (e) {
    ElMessage.error('加载用户信息失败')
  } finally {
    loading.value = false
  }
}

const ordersLoading = ref(false)
const ordersList = ref([])
const ordersTotal = ref(0)
const ordersQuery = reactive({ current: 1, size: 10 })

async function loadOrders() {
  ordersLoading.value = true
  try {
    const res = await pageOrders({ ...ordersQuery, userId: userId.value })
    const page = res.data || {}
    ordersList.value = page.records || []
    ordersTotal.value = Number(page.total) || 0
  } catch (e) {
    ElMessage.error('加载会员订单失败')
  } finally {
    ordersLoading.value = false
  }
}

function orderStatusType(status) {
  return (
    { paid: 'success', pending: 'warning', cancelled: 'info', refunded: 'danger' }[status] || 'info'
  )
}

function orderStatusText(status) {
  return (
    { paid: '已支付', pending: '待支付', cancelled: '已取消', refunded: '已退款' }[status] || status
  )
}

function planTypeText(type) {
  return { recharge: '积分充值', membership: '会员订阅' }[type] || type
}

const tasksLoading = ref(false)
const tasksList = ref([])
const tasksTotal = ref(0)
const tasksQuery = reactive({ current: 1, size: 10 })

async function loadTasks() {
  tasksLoading.value = true
  try {
    const res = await pageTasks({ ...tasksQuery, userId: userId.value })
    const page = res.data || {}
    tasksList.value = page.records || []
    tasksTotal.value = Number(page.total) || 0
  } catch (e) {
    ElMessage.error('加载用户任务失败')
  } finally {
    tasksLoading.value = false
  }
}

function taskStatusType(status) {
  return (
    { SUCCESS: 'success', RUNNING: 'warning', PENDING: 'info', FAILED: 'danger' }[status] || 'info'
  )
}

const kbLoading = ref(false)
const kbList = ref([])
const kbTotal = ref(0)
const kbQuery = reactive({ current: 1, size: 10 })

async function loadKb() {
  kbLoading.value = true
  try {
    const res = await pageKbDocuments({ ...kbQuery, userId: userId.value })
    const page = res.data || {}
    kbList.value = page.records || []
    kbTotal.value = Number(page.total) || 0
  } catch (e) {
    ElMessage.error('加载知识库失败')
  } finally {
    kbLoading.value = false
  }
}

function kbIndexStatusText(status) {
  return { 1: '待处理', 2: '处理中', 3: '已索引', 4: '失败' }[status] || '未知'
}

function kbIndexStatusType(status) {
  return { 3: 'success', 2: 'warning', 1: 'info', 4: 'danger' }[status] || 'info'
}

function kbAuditStatusText(status) {
  return { 1: '待审核', 2: '已通过', 3: '已拒绝' }[status] || '-'
}

const logsLoading = ref(false)
const logsList = ref([])
const logsTotal = ref(0)
const logsQuery = reactive({ current: 1, size: 10 })

async function loadLogs() {
  logsLoading.value = true
  try {
    const res = await pagePointsLog({ ...logsQuery, userId: userId.value })
    const page = res.data || {}
    logsList.value = page.records || []
    logsTotal.value = Number(page.total) || 0
  } catch (e) {
    ElMessage.error('加载积分流水失败')
  } finally {
    logsLoading.value = false
  }
}

function logTypeText(type) {
  return { recharge: '充值', consume: '消耗' }[type] || type
}

function logTypeType(type) {
  return type === 'recharge' ? 'success' : 'warning'
}

/* ============================================================
 * 用户 360 写操作：充值、调级、启停
 * ========================================================== */
const totpVisible = ref(false)
const totpAction = ref('recharge')
const actionLoading = ref(false)
const rechargeAmount = ref(100)
const levelDialogVisible = ref(false)
const levelForm = reactive({ targetLevel: null, expireAt: '' })

async function openRecharge() {
  try {
    const { value } = await ElMessageBox.prompt('请输入充值积分数量', '用户充值', {
      inputPattern: /^[1-9]\d*$/,
      inputErrorMessage: '请输入正整数',
      inputValue: '100'
    })
    rechargeAmount.value = Number(value)
    totpAction.value = 'recharge'
    totpVisible.value = true
  } catch (e) {
    // 取消
  }
}

function openLevelDialog() {
  levelForm.targetLevel = userInfo.value ? userInfo.value.membershipLevel : 1
  levelForm.expireAt = ''
  levelDialogVisible.value = true
}

function submitLevel() {
  if (!levelForm.targetLevel) {
    ElMessage.warning('请选择目标等级')
    return
  }
  totpAction.value = 'level'
  totpVisible.value = true
}

async function onTotpVerified(totpCode) {
  actionLoading.value = true
  try {
    if (totpAction.value === 'recharge') {
      await rechargePoints(userId.value, {
        amount: rechargeAmount.value,
        remark: '管理员在用户详情充值',
        totpCode
      })
      ElMessage.success('充值成功')
    } else if (totpAction.value === 'level') {
      await upgradeMembership({
        userId: Number(userId.value),
        targetLevel: levelForm.targetLevel,
        expireAt: levelForm.expireAt ? `${levelForm.expireAt}T23:59:59` : null,
        totpCode
      })
      ElMessage.success('会员等级已调整')
      levelDialogVisible.value = false
    }
    await loadUserInfo()
    refreshCurrentTab()
  } catch (e) {
    // 拦截器已提示
  } finally {
    actionLoading.value = false
  }
}

async function toggleUserStatus() {
  if (!userInfo.value) return
  const next = Number(userInfo.value.status) === 1 ? 0 : 1
  try {
    await ElMessageBox.confirm(
      `确认${next === 1 ? '启用' : '停用'}用户「${userInfo.value.username}」？`,
      '状态变更',
      { type: 'warning' }
    )
    await updateUserStatus(userId.value, next)
    ElMessage.success(next === 1 ? '已启用' : '已停用')
    await loadUserInfo()
  } catch (e) {
    // 取消或失败
  }
}

function refreshCurrentTab() {
  if (activeTab.value === 'orders') loadOrders()
  else if (activeTab.value === 'tasks') loadTasks()
  else if (activeTab.value === 'kb') loadKb()
  else if (activeTab.value === 'permissions') loadPermissions()
  else if (activeTab.value === 'logs') loadLogs()
  else if (activeTab.value === 'loginLogs') loadLoginLogs()
  else if (activeTab.value === 'timeline') loadTimeline()
}

/* ============================================================
 * 功能权限：用户授权合并进用户 360，不再跳转独立页面
 * ========================================================== */
const permLoading = ref(false)
const permSaving = ref(false)
const allUserPermissions = ref([])
const grantedPermissionCodes = ref([])

const permissionGroups = computed(() => {
  const groups = new Map()
  for (const p of allUserPermissions.value) {
    const prefix = (p.code || '').split(':')[1] || 'other'
    if (!groups.has(prefix)) groups.set(prefix, [])
    groups.get(prefix).push(p)
  }
  return Array.from(groups, ([prefix, items]) => ({ prefix, items }))
})

async function loadPermissions() {
  permLoading.value = true
  try {
    const [allRes, userRes] = await Promise.all([
      listUserSidePermissions(),
      getUserPermissions(userId.value)
    ])
    allUserPermissions.value = allRes.data || []
    grantedPermissionCodes.value = (userRes.data || []).map((p) => p.code)
  } catch (e) {
    ElMessage.error('加载功能权限失败')
  } finally {
    permLoading.value = false
  }
}

async function savePermissions() {
  permSaving.value = true
  try {
    await grantUserPermissions(userId.value, grantedPermissionCodes.value)
    ElMessage.success('功能权限已保存')
  } catch (e) {
    // 拦截器已提示
  } finally {
    permSaving.value = false
  }
}

/* ============================================================
 * 登录记录 / 操作时间线
 * ========================================================== */
const loginLogsLoading = ref(false)
const loginLogsList = ref([])
const loginLogsTotal = ref(0)
const loginLogsQuery = reactive({ current: 1, size: 10 })

async function loadLoginLogs() {
  loginLogsLoading.value = true
  try {
    const res = await getUserLoginLogs(userId.value, { ...loginLogsQuery })
    const page = res.data || {}
    loginLogsList.value = page.records || []
    loginLogsTotal.value = Number(page.total) || 0
  } catch (e) {
    ElMessage.error('加载登录记录失败')
  } finally {
    loginLogsLoading.value = false
  }
}

const timelineLoading = ref(false)
const timelineList = ref([])
const timelineTotal = ref(0)
const timelineQuery = reactive({ current: 1, size: 10 })

async function loadTimeline() {
  timelineLoading.value = true
  try {
    const res = await getUserTimeline(userId.value, { ...timelineQuery })
    const page = res.data || {}
    timelineList.value = page.records || []
    timelineTotal.value = Number(page.total) || 0
  } catch (e) {
    ElMessage.error('加载操作时间线失败')
  } finally {
    timelineLoading.value = false
  }
}

watch(activeTab, (newTab) => {
  if (loadedTabs.value.has(newTab)) return
  loadedTabs.value.add(newTab)
  if (newTab === 'orders') loadOrders()
  else if (newTab === 'tasks') loadTasks()
  else if (newTab === 'kb') loadKb()
  else if (newTab === 'permissions') loadPermissions()
  else if (newTab === 'logs') loadLogs()
  else if (newTab === 'loginLogs') loadLoginLogs()
  else if (newTab === 'timeline') loadTimeline()
})

function goBack() {
  router.push('/users')
}

onMounted(() => {
  loadedTabs.value.add('info')
  loadUserInfo()
  loadMemberships()
})
</script>

<template>
  <div v-loading="loading" class="user-detail-page std-page">
    <header class="std-detail-head">
      <div class="std-detail-head-left">
        <el-button link class="back-link" @click="goBack">
          <el-icon><ArrowLeft /></el-icon>
          <span>返回用户列表</span>
        </el-button>
        <div class="std-detail-title-row">
          <h1 class="std-detail-title">
            {{ userInfo ? userInfo.nickname || userInfo.username : '用户详情' }}
          </h1>
          <el-tag v-if="userInfo" :type="statusType(userInfo.status)" effect="light" round>
            {{ statusText(userInfo.status) }}
          </el-tag>
        </div>
      </div>
      <div v-if="userInfo" class="std-detail-head-right">
        <el-button @click="openRecharge">充值积分</el-button>
        <el-button @click="openLevelDialog">调整等级</el-button>
        <el-button
          :type="Number(userInfo.status) === 1 ? 'danger' : 'success'"
          @click="toggleUserStatus"
        >
          {{ Number(userInfo.status) === 1 ? '停用用户' : '启用用户' }}
        </el-button>
      </div>
    </header>

    <el-tabs v-model="activeTab" class="std-tabs">
      <el-tab-pane label="基本信息" name="info" lazy>
        <div v-if="userInfo">
          <section class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">I</span>
              <h2 class="std-section-title">基本信息</h2>
            </div>
            <div class="std-section-body">
              <div class="detail-grid">
                <div class="detail-item">
                  <span class="detail-label">用户ID</span>
                  <span class="detail-value id-text">{{ userInfo.id }}</span>
                </div>
                <div class="detail-item">
                  <span class="detail-label">用户名</span>
                  <span class="detail-value">{{ userInfo.username }}</span>
                </div>
                <div class="detail-item">
                  <span class="detail-label">昵称</span>
                  <span class="detail-value">{{ userInfo.nickname }}</span>
                </div>
                <div class="detail-item">
                  <span class="detail-label">邮箱</span>
                  <span class="detail-value">{{ userInfo.email || '-' }}</span>
                </div>
                <div class="detail-item">
                  <span class="detail-label">状态</span>
                  <span class="detail-value">
                    <span class="std-tag" :class="statusType(userInfo.status)">
                      {{ statusText(userInfo.status) }}
                    </span>
                  </span>
                </div>
                <div class="detail-item">
                  <span class="detail-label">注册时间</span>
                  <span class="detail-value">{{ formatTime(userInfo.createTime) }}</span>
                </div>
              </div>
            </div>
          </section>

          <section class="std-section">
            <div class="std-section-head">
              <span class="std-section-num">II</span>
              <h2 class="std-section-title">会员与积分</h2>
            </div>
            <div class="std-section-body">
              <div class="detail-grid">
                <div class="detail-item">
                  <span class="detail-label">会员等级</span>
                  <span class="detail-value">
                    <span class="std-tag" :class="levelTagType(userInfo.membershipLevel)">
                      {{ levelText(userInfo.membershipLevel) }}
                    </span>
                  </span>
                </div>
                <div class="detail-item">
                  <span class="detail-label">会员到期</span>
                  <span class="detail-value">{{
                    userInfo.membershipExpire ? formatTime(userInfo.membershipExpire) : '-'
                  }}</span>
                </div>
                <div class="detail-item">
                  <span class="detail-label">积分余额</span>
                  <span class="detail-value points-value">
                    {{
                      pointsBalance != null
                        ? Number(pointsBalance).toLocaleString()
                        : userInfo.points != null
                          ? Number(userInfo.points).toLocaleString()
                          : '0'
                    }}
                  </span>
                </div>
              </div>
            </div>
          </section>
        </div>
        <div v-else-if="!loading" class="std-empty">
          <span class="std-empty-icon">
            <el-icon><User /></el-icon>
          </span>
          <p class="std-empty-title">暂无数据</p>
          <p class="std-empty-desc">该用户不存在或已被删除</p>
        </div>
      </el-tab-pane>

      <el-tab-pane label="会员订单" name="orders" lazy>
        <div class="std-table-card">
          <div class="std-table-head">
            <div class="std-table-head-left">
              <h3 class="std-table-title">会员订单记录</h3>
              <span class="std-table-count">共 {{ ordersTotal }} 条</span>
            </div>
          </div>
          <el-table v-loading="ordersLoading" :data="ordersList" style="width: 100%">
            <el-table-column prop="orderNo" label="订单号" min-width="180" />
            <el-table-column label="类型" width="120">
              <template #default="{ row }">
                <span class="std-tag">{{ planTypeText(row.planType) }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="planName" label="套餐名称" min-width="140" />
            <el-table-column prop="credits" label="积分数量" width="120" align="center" />
            <el-table-column prop="amount" label="金额(元)" width="110" align="center">
              <template #default="{ row }">¥{{ Number(row.amount || 0).toFixed(2) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="100" align="center">
              <template #default="{ row }">
                <span class="std-tag" :class="orderStatusType(row.status)">{{
                  orderStatusText(row.status)
                }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="payMethod" label="支付方式" width="110" />
            <el-table-column label="支付时间" width="160">
              <template #default="{ row }">{{ formatTime(row.paidAt) }}</template>
            </el-table-column>
            <el-table-column label="创建时间" width="160">
              <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
            </el-table-column>
          </el-table>
          <div v-if="!ordersLoading && ordersList.length === 0" class="std-empty">
            <p class="std-empty-title">暂无订单记录</p>
          </div>
          <div v-if="ordersTotal > 0" class="std-table-foot">
            <PaginationBar
              v-model:current="ordersQuery.current"
              v-model:size="ordersQuery.size"
              :total="ordersTotal"
              :page-sizes="[10, 20, 50]"
              @change="loadOrders"
            />
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="用户任务" name="tasks" lazy>
        <div class="std-table-card">
          <div class="std-table-head">
            <div class="std-table-head-left">
              <h3 class="std-table-title">用户任务记录</h3>
              <span class="std-table-count">共 {{ tasksTotal }} 条</span>
            </div>
          </div>
          <el-table v-loading="tasksLoading" :data="tasksList" style="width: 100%">
            <el-table-column
              prop="id"
              label="任务ID"
              min-width="120"
              align="center"
              class-name="id-text"
            >
              <template #default="{ row }">
                <span class="id-text">{{ row.id }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="platform" label="平台" width="100" />
            <el-table-column prop="brand" label="品牌" min-width="120" />
            <el-table-column prop="module" label="模块" width="100" />
            <el-table-column prop="llmModel" label="模型" width="130" />
            <el-table-column label="状态" width="100" align="center">
              <template #default="{ row }">
                <span class="std-tag" :class="taskStatusType(row.status)">{{ row.status }}</span>
              </template>
            </el-table-column>
            <el-table-column label="Token" width="120" align="center">
              <template #default="{ row }">
                <span v-if="row.totalTokens">{{ row.totalTokens }}</span>
                <span v-else class="muted">-</span>
              </template>
            </el-table-column>
            <el-table-column label="耗时" width="100" align="center">
              <template #default="{ row }">
                <span v-if="row.durationMs">{{ (row.durationMs / 1000).toFixed(1) }}s</span>
                <span v-else class="muted">-</span>
              </template>
            </el-table-column>
            <el-table-column label="创建时间" width="160">
              <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
            </el-table-column>
            <el-table-column label="完成时间" width="160">
              <template #default="{ row }">{{ formatTime(row.finishTime) }}</template>
            </el-table-column>
          </el-table>
          <div v-if="!tasksLoading && tasksList.length === 0" class="std-empty">
            <p class="std-empty-title">暂无任务记录</p>
          </div>
          <div v-if="tasksTotal > 0" class="std-table-foot">
            <PaginationBar
              v-model:current="tasksQuery.current"
              v-model:size="tasksQuery.size"
              :total="tasksTotal"
              :page-sizes="[10, 20, 50]"
              @change="loadTasks"
            />
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="知识库" name="kb" lazy>
        <div class="std-table-card">
          <div class="std-table-head">
            <div class="std-table-head-left">
              <h3 class="std-table-title">知识库文档</h3>
              <span class="std-table-count">共 {{ kbTotal }} 条</span>
            </div>
          </div>
          <el-table v-loading="kbLoading" :data="kbList" style="width: 100%">
            <el-table-column
              prop="id"
              label="ID"
              min-width="120"
              align="center"
              class-name="id-text"
            >
              <template #default="{ row }">
                <span class="id-text">{{ row.id }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="title" label="文档标题" min-width="180" />
            <el-table-column prop="docType" label="类型" width="100" />
            <el-table-column label="索引状态" width="100" align="center">
              <template #default="{ row }">
                <span class="std-tag" :class="kbIndexStatusType(row.indexStatus)">{{
                  kbIndexStatusText(row.indexStatus)
                }}</span>
              </template>
            </el-table-column>
            <el-table-column label="审核状态" width="100" align="center">
              <template #default="{ row }">{{ kbAuditStatusText(row.auditStatus) }}</template>
            </el-table-column>
            <el-table-column prop="segmentCount" label="分段数" width="90" align="center" />
            <el-table-column label="文件大小" width="100" align="center">
              <template #default="{ row }">
                <span v-if="row.fileSize">{{ (row.fileSize / 1024).toFixed(1) }}KB</span>
                <span v-else class="muted">-</span>
              </template>
            </el-table-column>
            <el-table-column label="创建时间" width="160">
              <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
            </el-table-column>
          </el-table>
          <div v-if="!kbLoading && kbList.length === 0" class="std-empty">
            <p class="std-empty-title">暂无知识库文档</p>
          </div>
          <div v-if="kbTotal > 0" class="std-table-foot">
            <PaginationBar
              v-model:current="kbQuery.current"
              v-model:size="kbQuery.size"
              :total="kbTotal"
              :page-sizes="[10, 20, 50]"
              @change="loadKb"
            />
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="功能权限" name="permissions" lazy>
        <div class="std-table-card">
          <div class="std-table-head">
            <div class="std-table-head-left">
              <h3 class="std-table-title">功能权限</h3>
              <span class="std-table-count">
                已授权 {{ grantedPermissionCodes.length }} / 共 {{ allUserPermissions.length }} 项
              </span>
            </div>
            <div class="std-table-head-right">
              <el-button type="primary" :loading="permSaving" @click="savePermissions">
                保存权限
              </el-button>
            </div>
          </div>
          <div v-loading="permLoading" class="perm-panel">
            <el-checkbox-group v-model="grantedPermissionCodes">
              <div v-for="group in permissionGroups" :key="group.prefix" class="perm-group">
                <div class="perm-group-title">{{ group.prefix }}</div>
                <div class="perm-items">
                  <el-checkbox v-for="p in group.items" :key="p.code" :value="p.code">
                    <span class="perm-name">{{ p.name }}</span>
                    <span class="perm-code">{{ p.code }}</span>
                  </el-checkbox>
                </div>
              </div>
            </el-checkbox-group>
            <div v-if="!permLoading && allUserPermissions.length === 0" class="std-empty">
              <p class="std-empty-title">暂无用户端权限点</p>
            </div>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="积分流水" name="logs" lazy>
        <div class="std-table-card">
          <div class="std-table-head">
            <div class="std-table-head-left">
              <h3 class="std-table-title">积分流水记录</h3>
              <span class="std-table-count">共 {{ logsTotal }} 条</span>
            </div>
          </div>
          <el-table v-loading="logsLoading" :data="logsList" style="width: 100%">
            <el-table-column
              prop="id"
              label="ID"
              min-width="120"
              align="center"
              class-name="id-text"
            >
              <template #default="{ row }">
                <span class="id-text">{{ row.id }}</span>
              </template>
            </el-table-column>
            <el-table-column label="类型" width="90" align="center">
              <template #default="{ row }">
                <span class="std-tag" :class="logTypeType(row.type)">{{
                  logTypeText(row.type)
                }}</span>
              </template>
            </el-table-column>
            <el-table-column label="变动金额" width="110" align="center">
              <template #default="{ row }">
                <span :class="row.changeAmount >= 0 ? 'amount-plus' : 'amount-minus'">
                  {{ row.changeAmount >= 0 ? '+' : '' }}{{ row.changeAmount }}
                </span>
              </template>
            </el-table-column>
            <el-table-column prop="balanceAfter" label="变动后余额" width="120" align="center" />
            <el-table-column prop="module" label="模块" width="100" />
            <el-table-column prop="refLlmModel" label="关联模型" width="130" />
            <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
            <el-table-column label="时间" width="160">
              <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
            </el-table-column>
          </el-table>
          <div v-if="!logsLoading && logsList.length === 0" class="std-empty">
            <p class="std-empty-title">暂无积分流水</p>
          </div>
          <div v-if="logsTotal > 0" class="std-table-foot">
            <PaginationBar
              v-model:current="logsQuery.current"
              v-model:size="logsQuery.size"
              :total="logsTotal"
              :page-sizes="[10, 20, 50]"
              @change="loadLogs"
            />
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="登录记录" name="loginLogs" lazy>
        <div class="std-table-card">
          <div class="std-table-head">
            <div class="std-table-head-left">
              <h3 class="std-table-title">登录记录</h3>
              <span class="std-table-count">共 {{ loginLogsTotal }} 条</span>
            </div>
          </div>
          <el-table v-loading="loginLogsLoading" :data="loginLogsList" style="width: 100%">
            <el-table-column label="结果" width="90" align="center">
              <template #default="{ row }">
                <span class="std-tag" :class="Number(row.success) === 1 ? 'success' : 'danger'">
                  {{ Number(row.success) === 1 ? '成功' : '失败' }}
                </span>
              </template>
            </el-table-column>
            <el-table-column prop="username" label="用户名" width="140" />
            <el-table-column prop="ip" label="IP" width="150" />
            <el-table-column prop="userAgent" label="客户端" min-width="220" show-overflow-tooltip />
            <el-table-column prop="message" label="说明" min-width="180" show-overflow-tooltip />
            <el-table-column label="时间" width="170">
              <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
            </el-table-column>
          </el-table>
          <div v-if="!loginLogsLoading && loginLogsList.length === 0" class="std-empty">
            <p class="std-empty-title">暂无登录记录</p>
          </div>
          <div v-if="loginLogsTotal > 0" class="std-table-foot">
            <PaginationBar
              v-model:current="loginLogsQuery.current"
              v-model:size="loginLogsQuery.size"
              :total="loginLogsTotal"
              :page-sizes="[10, 20, 50]"
              @change="loadLoginLogs"
            />
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="操作时间线" name="timeline" lazy>
        <div class="std-table-card">
          <div class="std-table-head">
            <div class="std-table-head-left">
              <h3 class="std-table-title">操作时间线</h3>
              <span class="std-table-count">共 {{ timelineTotal }} 条</span>
            </div>
          </div>
          <el-table v-loading="timelineLoading" :data="timelineList" style="width: 100%">
            <el-table-column label="结果" width="90" align="center">
              <template #default="{ row }">
                <span class="std-tag" :class="row.result === 'success' ? 'success' : 'danger'">
                  {{ row.result === 'success' ? '成功' : '失败' }}
                </span>
              </template>
            </el-table-column>
            <el-table-column prop="adminUsername" label="操作人" width="130" />
            <el-table-column prop="module" label="模块" width="110" />
            <el-table-column prop="action" label="操作" min-width="200" show-overflow-tooltip />
            <el-table-column prop="requestPath" label="请求路径" min-width="220" show-overflow-tooltip />
            <el-table-column prop="ip" label="IP" width="140" />
            <el-table-column label="时间" width="170">
              <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
            </el-table-column>
          </el-table>
          <div v-if="!timelineLoading && timelineList.length === 0" class="std-empty">
            <p class="std-empty-title">暂无操作记录</p>
          </div>
          <div v-if="timelineTotal > 0" class="std-table-foot">
            <PaginationBar
              v-model:current="timelineQuery.current"
              v-model:size="timelineQuery.size"
              :total="timelineTotal"
              :page-sizes="[10, 20, 50]"
              @change="loadTimeline"
            />
          </div>
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="levelDialogVisible" title="调整会员等级" width="420px">
      <el-form label-width="90px">
        <el-form-item label="目标等级">
          <el-select v-model="levelForm.targetLevel" placeholder="请选择等级" style="width: 100%">
            <el-option
              v-for="m in memberships"
              :key="m.id"
              :value="m.level"
              :label="`${m.name} (L${m.level})`"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="到期时间">
          <el-date-picker
            v-model="levelForm.expireAt"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="留空默认一个月"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="levelDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="actionLoading" @click="submitLevel">确定</el-button>
      </template>
    </el-dialog>

    <TotpVerifyDialog v-model:visible="totpVisible" @verified="onTotpVerified" />
  </div>
</template>

<style scoped>
.user-detail-page {
  padding: 32px 8px 80px;
}

.std-detail-head-left {
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex: 1;
  min-width: 320px;
}

.std-detail-head-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.std-detail-title-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.std-detail-title {
  margin: 0;
  font-size: 26px;
  font-weight: 700;
  color: var(--ds-text);
  font-family: var(--ds-font-display);
  letter-spacing: -0.01em;
  line-height: 1.2;
}

.back-link {
  font-family: var(--ds-font-body);
  font-size: 13px;
  color: var(--ds-text-secondary);
  padding: 0;
}

.back-link:hover {
  color: var(--ds-primary);
}

.back-link .el-icon {
  margin-right: 4px;
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 0;
}

.detail-item {
  padding: 16px 20px;
  border-bottom: 1px solid var(--ds-border-light);
  border-right: 1px solid var(--ds-border-light);
}

.detail-item:nth-child(3n) {
  border-right: none;
}

.detail-item:nth-last-child(-n + 3) {
  border-bottom: none;
}

.detail-label {
  display: block;
  font-family: var(--ds-font-body);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.1em;
  text-transform: none;
  color: var(--ds-text-tertiary);
  margin-bottom: 8px;
}

.detail-value {
  display: block;
  font-family: var(--ds-font-body);
  font-size: 15px;
  color: var(--ds-text);
  line-height: 1.5;
}

.points-value {
  font-family: var(--ds-font-display);
  font-size: 22px;
  font-weight: 700;
  color: var(--ds-primary);
  letter-spacing: 0.01em;
}

.amount-plus {
  color: var(--ds-success);
  font-weight: 600;
}

.amount-minus {
  color: var(--ds-danger);
  font-weight: 600;
}

.muted {
  color: var(--ds-text-tertiary);
}

.perm-panel {
  padding: 16px 20px 24px;
  min-height: 120px;
}

.perm-group {
  margin-bottom: 18px;
}

.perm-group-title {
  font-family: var(--ds-font-body);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  color: var(--ds-text-tertiary);
  margin-bottom: 10px;
}

.perm-items {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 20px;
}

.perm-name {
  color: var(--ds-text);
}

.perm-code {
  margin-left: 8px;
  font-family: var(--ds-font-mono);
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

@media (max-width: 900px) {
  .detail-grid {
    grid-template-columns: repeat(2, 1fr);
  }

  .detail-item:nth-child(3n) {
    border-right: 1px solid var(--ds-border-light);
  }

  .detail-item:nth-child(2n) {
    border-right: none;
  }

  .detail-item:nth-last-child(-n + 3) {
    border-bottom: 1px solid var(--ds-border-light);
  }

  .detail-item:nth-last-child(-n + 2) {
    border-bottom: none;
  }
}
</style>
