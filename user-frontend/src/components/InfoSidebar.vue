<script setup>
import { ref, computed, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  ArrowRight,
  Discount,
  EditPen,
  Document,
  Wallet,
  Setting
} from '@element-plus/icons-vue'
import { useAuthStore } from '../store/auth'
import { getPoints } from '../api/generate'
import { getMembershipBenefits } from '../api/membership'
import { getUserTasks } from '../api/task'
import { taskTitle, taskSubtitle } from '../utils/taskLabels'

const router = useRouter()
const authStore = useAuthStore()

const points = ref(null)
const pointsLoading = ref(false)
const benefits = ref([])
const tasks = ref([])
const tasksLoading = ref(false)

const membershipLevel = computed(() => authStore.userInfo?.membershipLevel || 1)
const levelNameMap = { 1: '免费', 2: 'Pro', 3: 'Pro+', 4: 'Ultra' }
const levelName = computed(() => levelNameMap[membershipLevel.value] || '免费')

const currentBenefit = computed(
  () => benefits.value.find((b) => b.level === membershipLevel.value) || null
)

const parseJsonArray = (raw) => {
  if (!raw) return []
  try {
    const arr = JSON.parse(raw)
    return Array.isArray(arr) ? arr : []
  } catch (e) {
    return []
  }
}

const featureCount = computed(() => parseJsonArray(currentBenefit.value?.permissionCodes).length)
const discountText = computed(() => {
  const b = currentBenefit.value
  if (!b || b.discount == null) return '原价'
  const d = Number(b.discount)
  if (!isFinite(d) || d >= 1) return '原价'
  const zhe = Math.round(d * 100) / 10
  return zhe % 1 === 0 ? `${zhe} 折` : `${zhe.toFixed(1)} 折`
})

const todayTasks = computed(() => {
  const today = new Date()
  const todayStr = today.toDateString()
  return tasks.value.filter((t) => {
    const d = new Date(
      String(t.createTime || '')
        .replace(/-/g, '/')
        .replace('T', ' ')
    )
    return d.toDateString() === todayStr
  }).length
})

const fetchData = async () => {
  if (!authStore.isLoggedIn) return
  pointsLoading.value = true
  tasksLoading.value = true
  try {
    const [pts, bens, tsks] = await Promise.all([
      getPoints().catch(() => null),
      getMembershipBenefits().catch(() => []),
      getUserTasks({ current: 1, size: 20, includeResults: false }).catch(() => ({ records: [] }))
    ])
    points.value = pts
    benefits.value = bens || []
    tasks.value = (tsks && tsks.records) || []
  } finally {
    pointsLoading.value = false
    tasksLoading.value = false
  }
}

watch(
  () => authStore.isLoggedIn,
  (val) => {
    if (val) fetchData()
  },
  { immediate: true }
)
</script>

<template>
  <div class="info-sidebar">
    <div class="is-inner">
      <!-- 用户信息卡片 -->
      <div class="is-card user-card">
        <div class="uc-avatar">
          <span class="uc-avatar-text">{{ authStore.nickname?.charAt(0) || '用' }}</span>
        </div>
        <div class="uc-info">
          <span class="uc-name">{{ authStore.nickname || '未登录' }}</span>
          <span class="uc-level" :class="`uc-level-${membershipLevel}`">
            {{ levelName }} 会员
          </span>
        </div>
        <el-button
          v-if="membershipLevel < 4"
          class="uc-upgrade-btn"
          size="small"
          type="primary"
          @click="router.push('/membership/upgrade')"
          >升级</el-button
        >
      </div>

      <!-- 积分卡片 -->
      <div class="is-card points-card" @click="router.push('/credits')">
        <div class="pc-header">
          <span class="pc-label">积分余额</span>
          <el-icon class="pc-arrow"><ArrowRight /></el-icon>
        </div>
        <div class="pc-value">
          <span v-if="pointsLoading" class="sk-bar" style="width: 100px"></span>
          <span v-else class="pc-number">{{ points ?? '--' }}</span>
        </div>
        <div class="pc-discount">
          <el-icon><Discount /></el-icon>
          <span>当前折扣：{{ discountText }}</span>
        </div>
      </div>

      <!-- 今日数据 -->
      <div class="is-card stats-card">
        <div class="sc-title">今日概览</div>
        <div class="sc-grid">
          <div class="sc-item">
            <span class="sc-value">{{ todayTasks }}</span>
            <span class="sc-label">今日任务</span>
          </div>
          <div class="sc-item">
            <span class="sc-value">{{ featureCount }}</span>
            <span class="sc-label">可用功能</span>
          </div>
        </div>
      </div>

      <!-- 最近任务 -->
      <div class="is-card recent-card">
        <div class="rc-header">
          <span class="rc-title">最近任务</span>
          <span class="rc-more" @click="router.push('/history')">全部 →</span>
        </div>
        <div v-loading="tasksLoading" class="rc-list">
          <div v-if="!tasksLoading && tasks.length === 0" class="rc-empty">暂无任务记录</div>
          <div
            v-for="task in tasks.slice(0, 3)"
            :key="task.id"
            class="rc-item"
            @click="router.push('/history')"
          >
            <div class="rc-dot"></div>
            <div class="rc-content">
              <span class="rc-name">{{ taskTitle(task) }}</span>
              <span class="rc-time">{{ taskSubtitle(task) }}</span>
            </div>
          </div>
        </div>
      </div>

      <!-- 快捷入口 -->
      <div class="is-card quick-card">
        <div class="qc-title">快捷入口</div>
        <div class="qc-grid">
          <div class="qc-item" @click="router.push('/generate')">
            <el-icon><EditPen /></el-icon>
            <span>生成内容</span>
          </div>
          <div class="qc-item" @click="router.push('/drafts')">
            <el-icon><Document /></el-icon>
            <span>草稿箱</span>
          </div>
          <div class="qc-item" @click="router.push('/credits/recharge')">
            <el-icon><Wallet /></el-icon>
            <span>充值积分</span>
          </div>
          <div class="qc-item" @click="router.push('/profile')">
            <el-icon><Setting /></el-icon>
            <span>设置</span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.info-sidebar {
  position: fixed;
  right: 20px;
  top: 88px;
  bottom: 20px;
  width: 280px;
  z-index: 80;
  display: flex;
  flex-direction: column;
  pointer-events: none;
}

.is-inner {
  pointer-events: auto;
  display: flex;
  flex-direction: column;
  gap: 16px;
  overflow-y: auto;
  padding-right: 4px;
  scrollbar-width: thin;
}

.is-inner::-webkit-scrollbar {
  width: 4px;
}

.is-inner::-webkit-scrollbar-thumb {
  background: rgba(212, 168, 87, 0.2);
  border-radius: 2px;
}

.is-card {
  background: var(--ds-bg);
  border: 1px solid var(--ds-border);
  border-radius: 14px;
  padding: 16px;
  box-shadow: 0 2px 8px rgba(26, 24, 20, 0.04);
  transition: all 0.2s ease;
}

.is-card:hover {
  border-color: rgba(212, 168, 87, 0.3);
  box-shadow: 0 4px 16px rgba(26, 24, 20, 0.08);
}

/* 用户卡片 */
.user-card {
  display: flex;
  align-items: center;
  gap: 12px;
  background: linear-gradient(135deg, rgba(212, 168, 87, 0.08), rgba(184, 144, 66, 0.03));
  border-color: rgba(212, 168, 87, 0.2);
}

.uc-avatar {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: linear-gradient(135deg, #d4a857, #b89042);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.uc-avatar-text {
  font-size: 18px;
  font-weight: 700;
  color: #fff;
}

.uc-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.uc-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.uc-level {
  font-size: 11px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 999px;
  width: fit-content;
}

.uc-level-1 {
  background: #f3f4f6;
  color: #6b7280;
}
.uc-level-2 {
  background: rgba(212, 168, 87, 0.15);
  color: #a8742f;
}
.uc-level-3 {
  background: rgba(201, 123, 58, 0.15);
  color: #c97b3a;
}
.uc-level-4 {
  background: #1a1814;
  color: #d4a857;
}

.uc-upgrade-btn {
  flex-shrink: 0;
  border-radius: 8px !important;
  font-size: 12px !important;
}

/* 积分卡片 */
.points-card {
  cursor: pointer;
  background: linear-gradient(135deg, rgba(212, 168, 87, 0.1), rgba(201, 123, 58, 0.05));
  border-color: rgba(212, 168, 87, 0.25);
}

.pc-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.pc-label {
  font-size: 12px;
  font-weight: 500;
  color: var(--ds-text-tertiary);
}

.pc-arrow {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  transition: transform 0.2s ease;
}

.points-card:hover .pc-arrow {
  transform: translateX(3px);
  color: var(--ds-primary);
}

.pc-value {
  margin-bottom: 10px;
}

.pc-number {
  font-family: var(--ds-font-display);
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-primary-dark);
  line-height: 1.2;
}

.pc-discount {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--ds-text-secondary);
  padding-top: 10px;
  border-top: 1px solid rgba(212, 168, 87, 0.15);
}

.pc-discount .el-icon {
  color: var(--ds-primary);
}

/* 数据统计卡片 */
.stats-card {
  padding: 14px 16px;
}

.sc-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 12px;
}

.sc-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.sc-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px;
  background: var(--ds-bg-page);
  border-radius: 10px;
  text-align: center;
}

.sc-value {
  font-family: var(--ds-font-display);
  font-size: 20px;
  font-weight: 700;
  color: var(--ds-primary-dark);
  line-height: 1.2;
}

.sc-label {
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

/* 最近任务卡片 */
.recent-card {
  padding: 14px 16px;
}

.rc-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.rc-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
}

.rc-more {
  font-size: 12px;
  color: var(--ds-primary);
  cursor: pointer;
  transition: color 0.2s ease;
}

.rc-more:hover {
  color: var(--ds-primary-light);
}

.rc-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 60px;
}

.rc-empty {
  text-align: center;
  font-size: 12px;
  color: var(--ds-text-tertiary);
  padding: 16px 0;
}

.rc-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.2s ease;
}

.rc-item:hover {
  background: var(--ds-bg-page);
}

.rc-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--ds-primary);
  flex-shrink: 0;
}

.rc-content {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.rc-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rc-time {
  font-size: 11px;
  color: var(--ds-text-tertiary);
}

/* 快捷入口卡片 */
.quick-card {
  padding: 14px 16px;
}

.qc-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 12px;
}

.qc-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.qc-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 12px 8px;
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.2s ease;
  font-size: 12px;
  color: var(--ds-text-secondary);
}

.qc-item:hover {
  background: rgba(212, 168, 87, 0.08);
  color: var(--ds-primary-dark);
}

.qc-item .el-icon {
  font-size: 20px;
  color: var(--ds-primary);
}

.sk-bar {
  display: inline-block;
  height: 28px;
  border-radius: 6px;
  background: linear-gradient(90deg, #faf2dd 25%, #f0dfb0 37%, #faf2dd 63%);
  background-size: 400px 100%;
  animation: shimmer 1.4s infinite linear;
}

@keyframes shimmer {
  0% {
    background-position: -200px 0;
  }
  100% {
    background-position: 200px 0;
  }
}

@media (max-width: 1400px) {
  .info-sidebar {
    display: none;
  }
}
</style>
