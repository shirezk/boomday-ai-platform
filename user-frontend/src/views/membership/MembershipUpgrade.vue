<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import {
  createMembershipOrder,
  getMembershipBenefits,
  getMembershipInfo,
  getMembershipPlans
} from '../../api/membership'
import { useAuthStore } from '../../store/auth'
import { membershipLevelName } from '../../utils/membershipLevels'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

/* 等级名称统一走全局字典，与后端 memberships.name 保持一致 */
const PERMISSION_GROUPS = [
  {
    key: 'marketing',
    name: 'AI 内容营销',
    codes: [
      'user:marketing:xiaohongshu',
      'user:marketing:douyin',
      'user:marketing:bilibili',
      'user:marketing:wechat',
      'user:marketing:weibo',
      'user:marketing:zhihu'
    ]
  },
  {
    key: 'creation',
    name: '图文与视频创作',
    codes: [
      'user:video_script',
      'user:ai_image',
      'user:ai_video',
      'user:ecommerce:product_set',
      'user:ecommerce:aplus',
      'user:ecommerce:wearing',
      'user:ecommerce:replica',
      'user:ecommerce:detail_page',
      'user:ecommerce:change_bg',
      'user:ecommerce:white_bg',
      'user:ecommerce:multi_view'
    ]
  },
  {
    key: 'office',
    name: '办公与研发',
    codes: [
      'user:office_document',
      'user:office_meeting',
      'user:office_ppt',
      'user:code_generator',
      'user:code_reviewer',
      'user:translate_text',
      'user:translate_document'
    ]
  },
  {
    key: 'voice',
    name: '语音与智能助手',
    codes: [
      'user:voice:tts',
      'user:voice:tts_design',
      'user:voice:tts_clone',
      'user:voice:asr',
      'chatbot:use',
      'chatbot:kb',
      'aiagent:use'
    ]
  },
  {
    key: 'data',
    name: '数据与运营',
    codes: [
      'data:use',
      'data:report',
      'data:source',
      'user:drafts',
      'user:content_calendar',
      'aitoearn:use',
      'aitoearn:market'
    ]
  }
]

const loading = ref(false)
const upgrading = ref(false)
const period = ref('monthly') // monthly | yearly
const benefits = ref([])
const currentLevel = ref(1)
const expireAt = ref(null)
// 后端返回的过期标记；未返回时按到期时间兜底
const expiredFlag = ref(false)

/* ---------- 数据解析工具 ---------- */
function parsePermissionCodes(raw) {
  if (!raw) return []
  if (Array.isArray(raw)) return raw.filter(Boolean)
  if (typeof raw !== 'string') return []
  const s = raw.trim()
  if (!s) return []
  if (s.startsWith('[')) {
    try {
      const arr = JSON.parse(s)
      return Array.isArray(arr) ? arr.filter(Boolean) : []
    } catch (e) {
      return []
    }
  }
  return s
    .split(',')
    .map((x) => x.trim())
    .filter(Boolean)
}

function levelName(level) {
  return membershipLevelName(level, '等级 ' + level)
}

/** 兼容后台自定义套餐名；英文默认名统一翻译为中文 */
function planName(plan) {
  const name = (plan?.name || '').trim()
  if (!name || !/[\u4e00-\u9fa5]/.test(name)) {
    return levelName(plan.level)
  }
  return name
}

function discountText(discount) {
  const d = Number(discount)
  if (!d || d >= 1) return '原价'
  return Math.round(d * 10) + ' 折'
}

function planPrice(b) {
  return Number(period.value === 'yearly' ? b.priceYearly : b.priceMonthly) || 0
}

/** 年付相比按月购买节省比例 */
function yearlySave(b) {
  const monthly = Number(b.priceMonthly) || 0
  const yearly = Number(b.priceYearly) || 0
  if (monthly <= 0 || yearly <= 0 || yearly >= monthly * 12) return 0
  return Math.round((1 - yearly / (monthly * 12)) * 100)
}

/** 每档套餐在各类别下的权益覆盖情况 */
function groupStats(b) {
  const owned = new Set(b.permissionCodes || [])
  return PERMISSION_GROUPS.map((group) => {
    const count = group.codes.filter((code) => owned.has(code)).length
    return {
      count,
      total: group.codes.length,
      full: count === group.codes.length,
      none: count === 0
    }
  })
}

function groupText(stat) {
  if (!stat) return '—'
  if (stat.full) return '全部'
  if (stat.none) return '—'
  return `${stat.count}/${stat.total} 项`
}

/** 卡片上的一句话权益摘要 */
function planHighlight(b) {
  const stats = groupStats(b)
  const names = PERMISSION_GROUPS.filter((g, i) => stats[i].full).map((g) => g.name)
  if (names.length) {
    return `含全部${names.slice(0, 2).join('、')}${names.length > 2 ? ` 等 ${names.length} 类` : ''}`
  }
  const partialCount = stats.filter((s) => s.count > 0).length
  return partialCount > 0 ? `覆盖 ${partialCount} 类功能` : '基础功能权益'
}

/** 预计算各套餐的类别覆盖，避免表格渲染时重复计算 */
const groupStatsByLevel = computed(() => {
  const map = {}
  benefits.value.forEach((b) => {
    map[b.level] = groupStats(b)
  })
  return map
})

/* ---------- 加载数据 ---------- */
async function fetchData() {
  loading.value = true
  try {
    const [info, plans, benefitsRaw] = await Promise.all([
      getMembershipInfo().catch(() => null),
      getMembershipPlans().catch(() => []),
      getMembershipBenefits().catch(() => [])
    ])

    if (info) {
      currentLevel.value = info.level || 1
      expireAt.value = info.expire || null
      expiredFlag.value = info.expired === true
    }

    const planList = Array.isArray(plans) ? plans : []
    const benefitList = Array.isArray(benefitsRaw) ? benefitsRaw : []

    const benefitMap = {}
    benefitList.forEach((it) => {
      if (it.level !== undefined && it.level !== null) benefitMap[it.level] = it
    })

    const merged = planList.map((p) => {
      const ben = benefitMap[p.level] || {}
      return {
        level: p.level,
        name: p.name || levelName(p.level),
        planId: p.id,
        priceMonthly: p.priceMonthly || 0,
        priceYearly: p.priceYearly || 0,
        monthlyCredits: ben.monthlyCredits != null ? ben.monthlyCredits : p.monthlyCredits || 0,
        discount: ben.discount != null ? ben.discount : p.discount || 1,
        permissionCodes: parsePermissionCodes(ben.permissionCodes)
      }
    })

    merged.sort((a, b) => a.level - b.level)
    benefits.value = merged
  } finally {
    loading.value = false
  }
}

/* ---------- 升级 ---------- */
async function upgrade(b) {
  if (!b.planId) {
    ElMessage.warning('当前套餐不可用，无法升级')
    return
  }
  upgrading.value = true
  try {
    const order = await createMembershipOrder({ planId: b.planId, period: period.value })
    if (order && order.id) {
      router.push({ path: '/membership/payment', query: { orderId: order.id } })
    } else {
      ElMessage.error('创建订单失败，请重试')
    }
  } catch (e) {
    // request.js 已统一提示，避免重复弹错
    if (!e || !e.__notified) {
      ElMessage.error(e?.message || '创建订单失败')
    }
  } finally {
    upgrading.value = false
  }
}

const isExpired = computed(() => {
  if (expiredFlag.value) return currentLevel.value > 1
  if (!expireAt.value) return false
  const time = new Date(String(expireAt.value).replace(' ', 'T')).getTime()
  return !Number.isNaN(time) && time < Date.now()
})

/** 当前档在有效期内可续费顺延；已过期时可重新购买同级 */
function canBuy(b) {
  if (b.level > currentLevel.value) return true
  // 免费版无需续费；付费档在有效期内可续费顺延，过期后可重新购买
  return b.level === currentLevel.value && currentLevel.value > 1 && !!b.planId
}

function btnText(b) {
  if (b.level === currentLevel.value) {
    if (currentLevel.value <= 1) return '当前等级'
    return isExpired.value ? '重新订阅' : '续费'
  }
  if (b.level < currentLevel.value) return '更低等级'
  return '升级'
}

const expireText = computed(() => {
  if (!expireAt.value) return ''
  return String(expireAt.value).replace('T', ' ').slice(0, 10)
})

const priceTip = computed(() => {
  if (!isExpired.value) return ''
  return '当前会员已过期，重新购买同级套餐后立即生效'
})

onMounted(async () => {
  if (!authStore.userInfo) {
    try {
      await authStore.fetchMe()
    } catch (e) {
      /* ignore */
    }
  }
  await fetchData()
})
</script>

<template>
  <div class="membership-upgrade-page">
    <div class="page-inner">
      <!-- 从无权限功能页跳转而来时提示需要开通对应权益 -->
      <el-alert
        v-if="route.query.feature"
        class="expired-alert"
        type="warning"
        :closable="false"
        show-icon
        title="当前功能需要开通对应权益"
      />
      <div class="page-header">
        <div>
          <h1>会员升级</h1>
          <p>选择套餐，升级后立即解锁对应功能</p>
        </div>
        <div v-if="expireText" class="current-meta">
          当前：<strong>{{ levelName(currentLevel) }}</strong>
          <span v-if="currentLevel > 1 && isExpired" class="expired-tag">已过期</span>
          <span v-else-if="currentLevel > 1">· 到期 {{ expireText }}</span>
        </div>
      </div>

      <div class="toolbar">
        <div class="period-switch">
          <span
            class="period-item"
            :class="{ active: period === 'monthly' }"
            @click="period = 'monthly'"
            >月付</span
          >
          <span
            class="period-item"
            :class="{ active: period === 'yearly' }"
            @click="period = 'yearly'"
            >年付</span
          >
        </div>
        <span class="toolbar-hint">年付更划算</span>
      </div>

      <el-alert
        v-if="priceTip"
        class="expired-alert"
        type="warning"
        :closable="false"
        show-icon
        :title="priceTip"
      />

      <el-row v-loading="loading" :gutter="16" class="plan-row">
        <el-col v-for="b in benefits" :key="b.level" :xs="24" :sm="12" :md="6">
          <div
            class="plan-card"
            :class="{ current: b.level === currentLevel, ultra: b.level === 4 }"
          >
            <div v-if="b.level === currentLevel" class="plan-badge">
              {{ isExpired ? '已过期' : '当前' }}
            </div>
            <div v-else-if="b.level === 4" class="plan-badge recommend">推荐</div>

            <h3 class="plan-name">{{ planName(b) }}</h3>
            <div class="plan-price">
              <span class="price">¥{{ planPrice(b) }}</span>
              <span class="period">/{{ period === 'yearly' ? '年' : '月' }}</span>
              <span v-if="period === 'yearly' && yearlySave(b)" class="save-tag">
                省{{ yearlySave(b) }}%
              </span>
            </div>

            <div class="plan-stats">
              <div class="stat-item">
                <strong>{{ b.monthlyCredits }}</strong>
                <span>每月积分</span>
              </div>
              <div class="stat-item">
                <strong>{{ discountText(b.discount) }}</strong>
                <span>积分折扣</span>
              </div>
              <div class="stat-item">
                <strong>{{ b.permissionCodes.length }}</strong>
                <span>项权益</span>
              </div>
            </div>

            <p class="plan-highlight">{{ planHighlight(b) }}</p>

            <el-button
              :type="canBuy(b) ? 'primary' : 'info'"
              :disabled="!canBuy(b)"
              :loading="upgrading"
              class="plan-btn"
              @click="upgrade(b)"
            >
              {{ btnText(b) }}
            </el-button>
          </div>
        </el-col>

        <el-col v-if="!loading && benefits.length === 0" :span="24">
          <el-empty description="暂无套餐数据" />
        </el-col>
      </el-row>

      <div v-if="benefits.length" class="compare-card">
        <div class="compare-head">
          <h3>权益对比</h3>
          <span>按功能类别合并展示，升级后自动解锁</span>
        </div>
        <div class="compare-scroll">
          <table class="compare-table">
            <thead>
              <tr>
                <th>权益</th>
                <th v-for="b in benefits" :key="b.level">{{ planName(b) }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(group, gi) in PERMISSION_GROUPS" :key="group.key">
                <td>{{ group.name }}</td>
                <td
                  v-for="b in benefits"
                  :key="b.level"
                  :class="{
                    full: groupStatsByLevel[b.level][gi].full,
                    none: groupStatsByLevel[b.level][gi].none
                  }"
                >
                  {{ groupText(groupStatsByLevel[b.level][gi]) }}
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <p class="compare-tip">
          “全部”表示该类别功能已全部开放；具体可用功能以套餐权益为准。
        </p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.membership-upgrade-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 56px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
  background: var(--ds-bg-page);
}

@media (max-width: 1200px) {
  .membership-upgrade-page {
    padding: 24px 24px 60px;
  }
}

.page-inner {
  max-width: 1100px;
  margin: 0 auto;
}

.page-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
  animation: fadeInUp 0.5s ease both;
}

.page-header h1 {
  font-family: var(--ds-font-display);
  font-size: 22px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 4px;
}

.page-header p {
  font-size: 13px;
  color: var(--ds-text-secondary);
  margin: 0;
}

.current-meta {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  white-space: nowrap;
}

.current-meta strong {
  color: var(--ds-primary-dark, #8a5a2b);
  font-weight: 700;
}

.expired-tag {
  margin-left: 6px;
  padding: 1px 6px;
  font-size: 11px;
  color: #c45656;
  background: #fef0f0;
  border-radius: 999px;
}

.expired-alert {
  margin-bottom: 14px;
}

/* 计费周期 */
.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 16px;
  animation: fadeInUp 0.5s ease 0.04s both;
}

.period-switch {
  display: inline-flex;
  padding: 3px;
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border);
  border-radius: 999px;
}

.period-item {
  padding: 5px 20px;
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  border-radius: 999px;
  cursor: pointer;
  transition: var(--ds-transition);
  user-select: none;
}

.period-item.active {
  color: #fff;
  background: linear-gradient(135deg, var(--ds-primary, #d4a857), var(--ds-primary-dark, #8a5a2b));
  box-shadow: 0 4px 12px -4px rgba(212, 168, 87, 0.5);
}

.toolbar-hint {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

/* 套餐卡片 */
.plan-row {
  animation: fadeInUp 0.5s ease 0.08s both;
}

.plan-card {
  position: relative;
  height: 100%;
  display: flex;
  flex-direction: column;
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius, 12px);
  padding: 18px 16px 16px;
  box-shadow: 0 2px 8px rgba(26, 24, 20, 0.06);
  transition: var(--ds-transition);
}

.plan-card:hover {
  transform: translateY(-4px);
  border-color: var(--ds-primary, #d4a857);
  box-shadow: var(--ds-shadow-hover);
}

.plan-card.current {
  border-color: var(--ds-primary, #d4a857);
  background: linear-gradient(180deg, rgba(212, 168, 87, 0.08), #fff 60%);
  box-shadow: 0 12px 32px -16px rgba(212, 168, 87, 0.5);
}

.plan-card.ultra {
  border-color: var(--ds-primary-dark, #8a5a2b);
}

.plan-badge {
  position: absolute;
  top: 12px;
  right: 12px;
  font-size: 10px;
  font-weight: 700;
  color: #fff;
  background: var(--ds-primary, #d4a857);
  padding: 2px 8px;
  border-radius: 999px;
}

.plan-badge.recommend {
  background: linear-gradient(135deg, #d4a857, #8a5a2b);
}

.plan-name {
  font-family: var(--ds-font-display);
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 8px;
}

.plan-price {
  display: flex;
  align-items: baseline;
  gap: 4px;
  margin-bottom: 14px;
}

.plan-price .price {
  font-family: var(--ds-font-display);
  font-size: 26px;
  font-weight: 800;
  color: var(--ds-primary-dark, #8a5a2b);
  letter-spacing: -0.02em;
}

.plan-price .period {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.save-tag {
  margin-left: 4px;
  padding: 1px 6px;
  font-size: 10px;
  color: #b4690e;
  background: #fff4e0;
  border-radius: 999px;
}

.plan-stats {
  display: flex;
  align-items: center;
  padding: 10px 4px;
  margin-bottom: 12px;
  background: var(--ds-bg-page, #faf8f4);
  border-radius: 8px;
}

.stat-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  flex: 1;
  gap: 2px;
}

.stat-item strong {
  font-family: var(--ds-font-display);
  font-size: 14px;
  font-weight: 700;
  color: var(--ds-primary-dark, #8a5a2b);
  line-height: 1.2;
}

.stat-item span {
  font-size: 10px;
  color: var(--ds-text-tertiary);
}

.plan-highlight {
  flex: 1;
  margin: 0 0 14px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--ds-text-secondary);
}

.plan-btn {
  width: 100%;
  border-radius: 8px !important;
  font-weight: 600;
  font-size: 13px;
}

/* 权益对比 */
.compare-card {
  margin-top: 20px;
  padding: 18px 18px 14px;
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border);
  border-radius: var(--ds-radius, 12px);
  animation: fadeInUp 0.5s ease 0.12s both;
}

.compare-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 12px;
}

.compare-head h3 {
  margin: 0;
  font-family: var(--ds-font-display);
  font-size: 15px;
  font-weight: 700;
  color: var(--ds-text);
}

.compare-head span {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.compare-scroll {
  overflow-x: auto;
}

.compare-table {
  width: 100%;
  min-width: 560px;
  border-collapse: collapse;
  font-size: 12px;
}

.compare-table th,
.compare-table td {
  padding: 10px 8px;
  text-align: center;
  border-bottom: 1px solid var(--ds-border);
  color: var(--ds-text-secondary);
  white-space: nowrap;
}

.compare-table th {
  font-weight: 600;
  color: var(--ds-text);
  background: var(--ds-bg-page, #faf8f4);
}

.compare-table th:first-child,
.compare-table td:first-child {
  text-align: left;
  padding-left: 12px;
}

.compare-table tbody tr:last-child td {
  border-bottom: none;
}

.compare-table td.full {
  color: var(--ds-primary-dark, #8a5a2b);
  font-weight: 700;
}

.compare-table td.none {
  color: var(--ds-text-tertiary);
}

.compare-tip {
  margin: 10px 0 0;
  font-size: 11px;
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
  .membership-upgrade-page {
    padding: 16px 14px 40px;
  }

  .page-header {
    flex-direction: column;
    align-items: flex-start;
  }

  .page-header h1 {
    font-size: 20px;
  }

  .plan-card {
    padding: 16px 14px;
  }
}
</style>
