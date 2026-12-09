<script setup>
import { onMounted, onUnmounted, ref, computed } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  listPlatforms,
  listAccounts,
  getAuthorizeUrl,
  checkAuthStatus,
  deleteAccount
} from '../../api/account'

const loading = ref(false)
const platforms = ref([])
const accounts = ref([])
const authorizing = ref({})
// 轮询定时器与开始时间按 platform+session 隔离，支持并发授权
const pollingTimers = {}
const pollingStarts = {}
const pollingFailures = {}

/* ---------- 状态映射 ---------- */
const statusMeta = (status) => {
  switch (status) {
    case 'active':
      return { label: '已授权', type: 'success' }
    case 'expired':
      return { label: '已过期', type: 'warning' }
    case 'disabled':
      return { label: '已禁用', type: 'info' }
    default:
      return { label: '未授权', type: 'info' }
  }
}

// 平台整体状态由该平台下所有账号聚合，避免只看首个账号
function platformStatus(list) {
  if (!list || !list.length) return 'unauthorized'
  const statuses = list.map((a) => a.status || 'active')
  if (statuses.every((s) => s === 'disabled')) return 'disabled'
  if (statuses.some((s) => s === 'expired')) return 'expired'
  if (statuses.some((s) => s === 'active')) return 'active'
  return statuses[0]
}

/* ---------- 合并平台元数据与已授权账号信息（同一平台支持多账号） ---------- */
const mergedList = computed(() => {
  const accountMap = {}
  for (const a of accounts.value) {
    if (!a || !a.platform) continue
    if (!accountMap[a.platform]) accountMap[a.platform] = []
    accountMap[a.platform].push(a)
  }
  return platforms.value.map((p) => {
    const list = accountMap[p.platformCode] || []
    return {
      ...p,
      accounts: list,
      authorized: list.length > 0,
      status: platformStatus(list)
    }
  })
})

// 已授权数量按账号统计，而不是按平台统计
const authorizedCount = computed(() => accounts.value.length)

/* ---------- 数据加载 ---------- */
const fetchData = async () => {
  loading.value = true
  try {
    const [pls, accs] = await Promise.all([listPlatforms(), listAccounts()])
    platforms.value = pls || []
    accounts.value = accs || []
  } catch (e) {
    platforms.value = []
    accounts.value = []
  } finally {
    loading.value = false
  }
}

/* ---------- 授权：获取 URL + 轮询授权状态 ---------- */
const addAuthorizing = (platform) => {
  authorizing.value[platform] = (authorizing.value[platform] || 0) + 1
}

const releaseAuthorizing = (platform) => {
  const next = (authorizing.value[platform] || 1) - 1
  if (next > 0) {
    authorizing.value[platform] = next
  } else {
    delete authorizing.value[platform]
  }
}

const handleAuthorize = async (platform) => {
  addAuthorizing(platform)
  try {
    const res = await getAuthorizeUrl(platform)
    const data = res || null
    if (data && data.url) {
      const popup = window.open(data.url, '_blank')
      if (!popup) {
        ElMessage.warning('浏览器拦截了授权弹窗，请允许弹窗后重试')
        releaseAuthorizing(platform)
        return
      }
      ElMessage.success('已打开授权页面，请在弹窗中完成授权，授权完成后将自动刷新')
      // 启动轮询（每个 session 独立计时，互不影响）
      startPolling(platform, data.sessionId)
    } else {
      ElMessage.warning('未获取到授权地址')
      releaseAuthorizing(platform)
    }
  } catch (e) {
    // request.js 已统一提示
    releaseAuthorizing(platform)
  }
}

/* ---------- 轮询授权状态：每 3 秒查询，超时 5 分钟 ---------- */
const startPolling = (platform, sessionId) => {
  const key = `${platform}:${sessionId || Date.now()}`
  if (pollingTimers[key]) {
    clearInterval(pollingTimers[key])
  }
  pollingStarts[key] = Date.now()
  pollingFailures[key] = 0
  pollingTimers[key] = setInterval(async () => {
    // 超时检查（5分钟）
    if (Date.now() - pollingStarts[key] > 5 * 60 * 1000) {
      clearPolling(key, platform)
      ElMessage.warning('授权超时，请重试')
      return
    }
    try {
      const res = await checkAuthStatus(platform, sessionId)
      // 后端授权未完成时返回 null，request.js 解包后就是 null，不能对 null 取属性
      const data = res || null
      pollingFailures[key] = 0
      if (data) {
        // data 不为 null 表示授权完成
        clearPolling(key, platform)
        ElMessage.success('授权成功')
        await fetchData()
      }
      // data 为 null 表示 pending，继续轮询
    } catch (e) {
      // 网络异常允许有限次数重试，连续失败 3 次后停止轮询
      pollingFailures[key] = (pollingFailures[key] || 0) + 1
      if (pollingFailures[key] >= 3) {
        clearPolling(key, platform)
        ElMessage.warning('授权状态查询失败，请稍后刷新页面查看结果')
      }
    }
  }, 3000)
}

// 仅清理当前 session 的定时器，避免并发授权互相覆盖
function clearPolling(key, platform) {
  if (pollingTimers[key]) {
    clearInterval(pollingTimers[key])
    delete pollingTimers[key]
  }
  delete pollingStarts[key]
  delete pollingFailures[key]
  releaseAuthorizing(platform)
}

/* ---------- 取消授权（按具体账号删除，不影响同平台其他账号） ---------- */
const handleRevoke = (account, platformName) => {
  const name = account.accountName || platformName
  ElMessageBox.confirm(
    `确定要取消「${name}」的授权吗？取消后将无法使用该账号一键发布。`,
    '取消授权',
    {
      confirmButtonText: '确定取消',
      cancelButtonText: '再想想',
      type: 'warning'
    }
  )
    .then(async () => {
      try {
        await deleteAccount(account.id)
        ElMessage.success('已取消授权')
        await fetchData()
      } catch (e) {
        // request.js 已统一提示
      }
    })
    .catch(() => {})
}

/* ---------- 格式化时间 ---------- */
const formatTime = (t) => {
  if (!t) return '-'
  return String(t).replace('T', ' ').slice(0, 19)
}

const isExpired = (status, expiresAt) => {
  if (status === 'expired') return true
  if (status === 'disabled' || !expiresAt) return false
  const time = new Date(String(expiresAt).replace(' ', 'T')).getTime()
  return !Number.isNaN(time) && time < Date.now()
}

onMounted(() => {
  fetchData()
})

onUnmounted(() => {
  // 清理所有并发授权的轮询定时器
  Object.keys(pollingTimers).forEach((key) => {
    clearInterval(pollingTimers[key])
    delete pollingTimers[key]
  })
})
</script>

<template>
  <div v-loading="loading" class="accounts-page">
    <div class="page-inner">
      <!-- 页头 -->
      <div class="page-header">
        <div>
          <h1 class="page-title">平台账号管理</h1>
          <p class="page-subtitle">授权并管理你的第三方平台账号，授权后可一键发布内容到各平台</p>
        </div>
        <div class="header-stat">
          <span class="stat-num">{{ authorizedCount }}</span>
          <span class="stat-label">个已授权账号</span>
        </div>
      </div>

      <!-- 平台卡片网格 -->
      <el-row :gutter="18" class="platform-grid">
        <el-col
          v-for="item in mergedList"
          :key="item.platformCode"
          :xs="24"
          :sm="12"
          :md="8"
          :lg="6"
        >
          <div
            class="platform-card"
            :class="{ authorized: item.authorized, expired: isExpired(item.status) }"
          >
            <div class="card-top">
              <div class="platform-icon">{{ item.icon }}</div>
              <div class="platform-info">
                <div class="platform-name">{{ item.name }}</div>
                <el-tag
                  :type="statusMeta(item.status).type"
                  size="small"
                  effect="light"
                  class="status-tag"
                >
                  {{ statusMeta(item.status).label }}
                </el-tag>
              </div>
            </div>

            <!-- 已授权：展示该平台全部账号 -->
            <div v-if="item.authorized && item.accounts.length" class="account-detail">
              <div v-for="acc in item.accounts" :key="acc.id" class="account-row">
                <div class="detail-row">
                  <img v-if="acc.avatar" :src="acc.avatar" class="account-avatar" alt="头像" />
                  <span v-else class="account-avatar-placeholder">{{
                    (acc.accountName || item.name).charAt(0)
                  }}</span>
                  <span class="account-name">{{ acc.accountName || '未获取昵称' }}</span>
                  <el-tag :type="statusMeta(acc.status).type" size="small" effect="plain">
                    {{ statusMeta(acc.status).label }}
                  </el-tag>
                </div>
                <div class="detail-row expiry">
                  <span class="detail-label">过期时间 {{ formatTime(acc.expiresAt) }}</span>
                  <el-button
                    v-if="isExpired(acc.status, acc.expiresAt)"
                    text
                    size="small"
                    type="primary"
                    @click="handleAuthorize(item.platformCode)"
                    >重新授权</el-button
                  >
                  <el-button text size="small" type="danger" @click="handleRevoke(acc, item.name)"
                    >取消</el-button
                  >
                </div>
              </div>
              <div class="account-count">共 {{ item.accounts.length }} 个账号</div>
            </div>

            <!-- 未授权占位 -->
            <div v-else class="account-placeholder">
              <span class="placeholder-text">授权后可发布内容到{{ item.name }}</span>
            </div>

            <!-- 操作按钮 -->
            <div class="card-actions">
              <el-button
                v-if="!item.authorized"
                type="primary"
                size="small"
                :loading="authorizing[item.platformCode]"
                @click="handleAuthorize(item.platformCode)"
              >
                授权
              </el-button>
              <template v-else>
                <el-button
                  size="small"
                  :loading="authorizing[item.platformCode]"
                  @click="handleAuthorize(item.platformCode)"
                >
                  新增账号
                </el-button>
              </template>
            </div>
          </div>
        </el-col>
      </el-row>
    </div>
  </div>
</template>

<style scoped>
.accounts-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 68px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
  background: var(--ds-bg-page);
}

.page-inner {
  max-width: 1240px;
  margin: 0 auto;
}

.page-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  margin-bottom: 28px;
  animation: fadeInUp 0.5s ease both;
}

.page-title {
  font-family: var(--ds-font-display);
  font-size: 26px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 8px;
  letter-spacing: -0.01em;
}

.page-subtitle {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
}

.header-stat {
  display: flex;
  align-items: baseline;
  gap: 4px;
  padding: 8px 16px;
  background: rgba(212, 168, 87, 0.1);
  border: 1px solid rgba(212, 168, 87, 0.22);
  border-radius: 10px;
  flex-shrink: 0;
}

.stat-num {
  font-family: var(--ds-font-display);
  font-size: 20px;
  font-weight: 700;
  color: var(--ds-primary-dark);
}

.stat-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.platform-grid {
  margin: 0 !important;
}

.platform-card {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius);
  padding: 20px 20px 18px;
  margin-bottom: 18px;
  box-shadow: var(--ds-shadow);
  transition: var(--ds-transition);
  display: flex;
  flex-direction: column;
  min-height: 200px;
  animation: fadeInUp 0.5s ease both;
}

.platform-card:hover {
  border-color: var(--ds-border-strong);
  box-shadow: var(--ds-shadow-hover);
  transform: translateY(-2px);
}

.platform-card.authorized {
  border-color: rgba(212, 168, 87, 0.4);
}

.platform-card.expired {
  border-color: rgba(230, 162, 60, 0.5);
}

.card-top {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 16px;
}

.platform-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  background: linear-gradient(135deg, rgba(212, 168, 87, 0.14), rgba(212, 168, 87, 0.05));
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26px;
  flex-shrink: 0;
}

.platform-info {
  flex: 1;
  min-width: 0;
}

.platform-name {
  font-family: var(--ds-font-display);
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
  margin-bottom: 6px;
  letter-spacing: -0.01em;
}

.status-tag {
  border-radius: 6px;
}

.account-detail {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 14px;
}

.account-row {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding-bottom: 8px;
  border-bottom: 1px dashed var(--ds-border);
}

.account-row:last-of-type {
  border-bottom: none;
  padding-bottom: 0;
}

.account-count {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.detail-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.account-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  object-fit: cover;
  border: 1px solid var(--ds-border);
}

.account-avatar-placeholder {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: #1a1814;
  color: var(--ds-primary);
  font-size: 13px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}

.account-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 180px;
}

.detail-label {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.detail-value {
  font-size: 12px;
  color: var(--ds-text-secondary);
  font-family: var(--ds-font-mono);
}

.account-placeholder {
  flex: 1;
  display: flex;
  align-items: center;
  margin-bottom: 14px;
}

.placeholder-text {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  line-height: 1.6;
}

.card-actions {
  display: flex;
  gap: 8px;
  padding-top: 14px;
  border-top: 1px solid var(--ds-border);
}

.card-actions .el-button {
  flex: 1;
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
  .accounts-page {
    padding: 24px 16px 60px;
  }
  .page-header {
    flex-direction: column;
    align-items: flex-start;
    gap: 14px;
  }
}
</style>
