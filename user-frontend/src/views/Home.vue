<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  Coin,
  TrendCharts,
  Document,
  CircleCheck,
  BellFilled
} from '@element-plus/icons-vue'
import { getUserOverview } from '../api/generate'
import { getUserTasks } from '../api/task'
import { useAuthStore } from '../store/auth'
import { navigateToTaskTool } from '../utils/taskNavigation'
import { taskTitle } from '../utils/taskLabels'
import OnboardingGuide from '../components/OnboardingGuide.vue'

const router = useRouter()
const authStore = useAuthStore()

/* ---------- 1. 顶部欢迎区 ---------- */
const now = new Date()
const weekdayMap = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六']
const todayText = computed(
  () =>
    `${now.getFullYear()}年${now.getMonth() + 1}月${now.getDate()}日 ${weekdayMap[now.getDay()]}`
)
const greeting = computed(() => {
  const h = now.getHours()
  if (h < 6) return '夜深了'
  if (h < 9) return '早上好'
  if (h < 12) return '上午好'
  if (h < 14) return '中午好'
  if (h < 18) return '下午好'
  return '晚上好'
})
const nickname = computed(() => authStore.nickname || '创作者')

/* ---------- Banner 轮播 ---------- */
const banners = [
  {
    id: 1,
    tag: '11 月重磅更新',
    title: 'AI 短视频工作室全流程升级',
    desc: '分镜脚本 → 关键帧 → 分镜视频 → 一键合成，支持镜头级微调与商品参考图一致性',
    cta: '立即体验',
    route: '/video-agent',
    gradient: 'linear-gradient(135deg,#8a5a2b 0%,#3d2a16 100%)'
  },
  {
    id: 2,
    tag: '电商工具箱',
    title: '商品图全套能力已上线',
    desc: '白底图 / 换背景 / 多视角 / 套图 / 详情页 / 服饰穿搭 / 爆款复刻，一站式出图',
    cta: '查看工具',
    route: '/ecommerce-product-set',
    gradient: 'linear-gradient(135deg,#c97b3a 0%,#5c4022 100%)'
  },
  {
    id: 3,
    tag: '大促季',
    title: '黑五 · 双11 返场素材一键出',
    desc: '爆款复刻 + 商品视频，几分钟出片，抓住大促最后一波流量',
    cta: '去创作',
    route: '/ecommerce-hit-replica',
    gradient: 'linear-gradient(135deg,#b89042 0%,#7a4f1e 100%)'
  },
  {
    id: 4,
    tag: '新人福利',
    title: '注册即送 500 积分',
    desc: '完成首次生成再赠 200 积分，11 月 30 日前注册有效，名额有限先到先得',
    cta: '立即领取',
    route: '/credits',
    gradient: 'linear-gradient(135deg,#d4a857 0%,#a8742f 100%)'
  }
]
const goBanner = (b) => {
  if (!b.route) return
  if (!authStore.isLoggedIn) {
    authStore.openAuthModal('login', b.route)
    return
  }
  router.push(b.route)
}

/* ---------- 2. 用量概览 ---------- */
const statsLoading = ref(true)
const overview = ref(null)
const points = computed(() => overview.value?.points ?? 0)
const monthConsumed = computed(() => overview.value?.monthConsumed ?? 0)
const taskTotal = computed(() => overview.value?.taskTotal ?? 0)
const successRate = computed(() => overview.value?.successRate ?? 0)

const parseDate = (t) => {
  if (!t) return null
  const d = new Date(String(t).replace(/-/g, '/').replace('T', ' '))
  return isNaN(d.getTime()) ? null : d
}

const fetchStats = async () => {
  statsLoading.value = true
  try {
    // 聚合接口一次返回积分/用量/任务/会员摘要，避免拉取大分页数据
    overview.value = await getUserOverview()
  } catch (e) {
    overview.value = null
  } finally {
    statsLoading.value = false
  }
}

const goCredits = () => router.push('/credits')

/* ---------- 2.5 会员权益摘要 ---------- */
const membershipLevel = computed(
  () => overview.value?.membershipLevel ?? authStore.userInfo?.membershipLevel ?? 1
)
const levelNameMap = { 1: '免费', 2: 'Pro', 3: 'Pro+', 4: 'Ultra' }
const levelName = computed(() => levelNameMap[membershipLevel.value] || '免费')

const featureCount = computed(() => overview.value?.featureCount ?? 0)
const modelCount = computed(() => overview.value?.modelCount ?? 0)

const discountText = computed(() => {
  const raw = overview.value?.discount
  if (raw == null) return '原价'
  const d = Number(raw)
  if (!isFinite(d) || d >= 1) return '原价'
  const zhe = Math.round(d * 100) / 10
  return zhe % 1 === 0 ? `${zhe} 折` : `${zhe.toFixed(1)} 折`
})

const monthlyCredits = computed(() => overview.value?.monthlyCredits ?? 0)

const goUpgrade = () => router.push('/membership/upgrade')

/* ---------- 3. 常用应用快捷入口 ---------- */
const appCategories = [
  { key: 'all', label: '全部' },
  { key: 'video', label: '视频创作' },
  { key: 'ecommerce', label: '电商商品图' },
  { key: 'content', label: '内容营销' },
  { key: 'office', label: '办公效率' },
  { key: 'dev', label: '数据与开发' }
]

const apps = [
  {
    name: 'AI短视频工作室',
    desc: '脚本·关键帧·视频·合成',
    icon: 'VideoCamera',
    route: '/video-agent',
    color: '#8a5a2b',
    category: 'video',
    isNew: true
  },
  {
    name: 'AI视频',
    desc: '文生视频 / 图生视频',
    icon: 'Film',
    route: '/ai-video',
    color: '#a8742f',
    category: 'video'
  },
  {
    name: 'AI配图',
    desc: '文生图 / 图生图',
    icon: 'Picture',
    route: '/ai-image',
    color: '#b89042',
    category: 'video'
  },
  {
    name: '视频脚本',
    desc: '分镜脚本自动生成',
    icon: 'VideoPlay',
    route: '/video-script',
    color: '#c97b3a',
    category: 'video'
  },
  {
    name: '语音合成',
    desc: '预置音色 / 音频复刻',
    icon: 'Microphone',
    route: '/voice/tts',
    color: '#d4a857',
    category: 'video'
  },
  {
    name: '商品套图',
    desc: '7 张标准套图一键生成',
    icon: 'Goods',
    route: '/ecommerce-product-set',
    color: '#8a5a2b',
    category: 'ecommerce',
    isNew: true
  },
  {
    name: '商品白底图',
    desc: '批量生成纯白底主图',
    icon: 'View',
    route: '/ecommerce-white-bg',
    color: '#a8742f',
    category: 'ecommerce',
    isNew: true
  },
  {
    name: '商品换背景',
    desc: '商品不变，一键换景',
    icon: 'Picture',
    route: '/ecommerce-change-bg',
    color: '#b89042',
    category: 'ecommerce'
  },
  {
    name: '商品多视角图',
    desc: '固定主体生成多视角',
    icon: 'RefreshRight',
    route: '/ecommerce-multi-view',
    color: '#c97b3a',
    category: 'ecommerce'
  },
  {
    name: '电商详情页',
    desc: '多模块整套详情页',
    icon: 'Document',
    route: '/ecommerce-detail-page',
    color: '#8a5a2b',
    category: 'ecommerce'
  },
  {
    name: 'A+详情',
    desc: '亚马逊 A+ 详情生成',
    icon: 'Files',
    route: '/ecommerce-aplus',
    color: '#a8742f',
    category: 'ecommerce'
  },
  {
    name: '服饰穿搭',
    desc: '模特穿戴图生成',
    icon: 'Avatar',
    route: '/ecommerce-wearing',
    color: '#b89042',
    category: 'ecommerce'
  },
  {
    name: '爆款复刻',
    desc: '爆款风格 AI 复刻',
    icon: 'MagicStick',
    route: '/ecommerce-hit-replica',
    color: '#c97b3a',
    category: 'ecommerce'
  },
  {
    name: '内容生成',
    desc: '多平台文案一键生成',
    icon: 'EditPen',
    route: '/generate',
    color: '#d4a857',
    category: 'content'
  },
  {
    name: '提示词模板',
    desc: '精选模板快速复用',
    icon: 'CollectionTag',
    route: '/prompts-gallery',
    color: '#b89042',
    category: 'content'
  },
  {
    name: '智能客服',
    desc: '7×24 自动应答',
    icon: 'ChatDotRound',
    route: '/chatbot/chat',
    color: '#c97b3a',
    category: 'content'
  },
  {
    name: '案例展示',
    desc: '精选优秀案例',
    icon: 'Trophy',
    route: '/showcases',
    color: '#a8742f',
    category: 'content'
  },
  {
    name: '品牌资产',
    desc: '品牌资料统一管理',
    icon: 'CollectionTag',
    route: '/brands',
    color: '#8a5a2b',
    category: 'content'
  },
  {
    name: '文档助手',
    desc: '长文撰写与润色',
    icon: 'Document',
    route: '/office/document',
    color: '#a8742f',
    category: 'office'
  },
  {
    name: 'PPT 生成',
    desc: '大纲一键成稿',
    icon: 'Files',
    route: '/office/ppt',
    color: '#b89042',
    category: 'office'
  },
  {
    name: '会议纪要',
    desc: '录音转写自动出纪要',
    icon: 'Memo',
    route: '/office/meeting',
    color: '#c97b3a',
    category: 'office'
  },
  {
    name: 'PRD 生成器',
    desc: '需求文档自动生成',
    icon: 'ChatLineRound',
    route: '/product/prd',
    color: '#d4a857',
    category: 'office'
  },
  {
    name: '文本翻译',
    desc: '多语种即时互译',
    icon: 'RefreshRight',
    route: '/translate/text',
    color: '#8a5a2b',
    category: 'office'
  },
  {
    name: '数据分析',
    desc: '自然语言取数',
    icon: 'DataAnalysis',
    route: '/data/query',
    color: '#a8742f',
    category: 'dev'
  },
  {
    name: 'SQL 工具',
    desc: 'SQL 优化与安全审计',
    icon: 'DataAnalysis',
    route: '/data/sql-tool',
    color: '#b89042',
    category: 'dev'
  },
  {
    name: '代码生成',
    desc: '需求即代码',
    icon: 'Cpu',
    route: '/code/generator',
    color: '#4d6bfe',
    category: 'dev'
  },
  {
    name: '技术文档',
    desc: '自动生成 API 文档',
    icon: 'ChatLineRound',
    route: '/document/generator',
    color: '#67c23a',
    category: 'dev'
  },
  {
    name: '安全审计',
    desc: '检测代码安全漏洞',
    icon: 'Lock',
    route: '/security/audit',
    color: '#f56c6c',
    category: 'dev'
  },
  {
    name: 'Canvas动画',
    desc: '生成动效代码',
    icon: 'Brush',
    route: '/canvas/animate',
    color: '#9b59b6',
    category: 'dev'
  }
]

const activeAppCategory = ref('all')
const visibleApps = computed(() =>
  activeAppCategory.value === 'all'
    ? apps
    : apps.filter((a) => a.category === activeAppCategory.value)
)
const handleAppClick = (app) => {
  if (app.route) router.push(app.route)
}

/* ---------- 4. 11 月推荐场景 ---------- */
const scenarios = [
  {
    id: 1,
    title: '黑五爆款短视频',
    desc: '商品分镜 + 关键帧 + 视频合成，一条龙出片',
    tag: '大促',
    platform: '抖音',
    icon: '🛍️',
    route: '/video-agent',
    gradient: 'linear-gradient(135deg,#8a5a2b 0%,#3d2a16 100%)'
  },
  {
    id: 2,
    title: '商品白底主图批量出',
    desc: '上传实拍图，批量输出平台合规白底图',
    tag: '电商',
    platform: '淘宝',
    icon: '🧊',
    route: '/ecommerce-white-bg',
    gradient: 'linear-gradient(135deg,#c97b3a 0%,#7a4f1e 100%)'
  },
  {
    id: 3,
    title: '秋冬服饰上身图',
    desc: '模特穿戴生成，免拍摄快速上新',
    tag: '服饰',
    platform: '天猫',
    icon: '🧥',
    route: '/ecommerce-wearing',
    gradient: 'linear-gradient(135deg,#b89042 0%,#8a5a2b 100%)'
  },
  {
    id: 4,
    title: '小红书秋冬种草',
    desc: '爆款标题 + 真人感正文 + 热门标签',
    tag: '种草',
    platform: '小红书',
    icon: '📕',
    route: '',
    gradient: 'linear-gradient(135deg,#d4a857 0%,#a8742f 100%)'
  },
  {
    id: 5,
    title: '圣诞礼盒详情页',
    desc: '卖点 / 场景 / 规格多模块详情一次生成',
    tag: '节日',
    platform: '京东',
    icon: '🎁',
    route: '/ecommerce-detail-page',
    gradient: 'linear-gradient(135deg,#a8742f 0%,#5c4022 100%)'
  },
  {
    id: 6,
    title: '年终总结 PPT',
    desc: '输入大纲，一键生成汇报演示文稿',
    tag: '办公',
    platform: '通用',
    icon: '📊',
    route: '/office/ppt',
    gradient: 'linear-gradient(135deg,#e0bc7a 0%,#8a5a2b 100%)'
  }
]
const goScenario = (s) => {
  if (s.route) {
    router.push(s.route)
    return
  }
  router.push({ path: '/generate', query: { platform: s.platform, brand: s.title } })
}

/* ---------- 5. 最近使用列表 ---------- */
const recentLoading = ref(false)
const recentTasks = ref([])

const statusMeta = {
  PENDING: { label: '待执行', cls: 'pending' },
  RUNNING: { label: '执行中', cls: 'running' },
  SUCCESS: { label: '成功', cls: 'success' },
  FAILED: { label: '失败', cls: 'failed' }
}
const statusLabel = (s) => (statusMeta[s] && statusMeta[s].label) || s || '-'
const statusClass = (s) => (statusMeta[s] && statusMeta[s].cls) || 'pending'

const platformColorMap = {
  小红书: '#ff2442',
  抖音: '#161823',
  B站: '#fb7299',
  公众号: '#07c160',
  微博: '#e6162d',
  知乎: '#0084ff',
  AI图片生成: '#b89042',
  AI视频生成: '#c97b3a'
}
const platformColor = (p) => platformColorMap[p] || '#d4a857'
const platformShort = (p) => {
  if (!p) return '任'
  if (p.startsWith('AI')) return p.slice(2, 4) || 'AI'
  return p.slice(0, 1)
}

// 部分功能任务没有品牌字段，用模块或任务说明兜底，避免显示「未命名任务」
const moduleLabelMap = {
  xhs: '小红书',
  prd: 'PRD文档',
  office: '办公文档',
  document: '技术文档',
  code: '代码助手',
  security: '安全审计',
  canvas: 'Canvas动画',
  translate: '翻译',
  voice: '语音',
  data: '数据分析',
  db_design: '数据库设计',
  audit: '内容审核',
  chatbot: '智能客服',
  publish: '发布'
}
const recentTaskPlatform = (row) => row.platform || moduleLabelMap[row.module] || '通用'
// 统一使用任务类型 + 关键信息命名，避免文本审核/翻译等任务都显示「未命名任务」
const recentTaskName = (row) => taskTitle(row)

const formatRelative = (t) => {
  const d = parseDate(t)
  if (!d) return t || ''
  const diff = Date.now() - d.getTime()
  const min = 60 * 1000
  const hour = 60 * min
  const day = 24 * hour
  if (diff < min) return '刚刚'
  if (diff < hour) return Math.floor(diff / min) + ' 分钟前'
  if (diff < day) return Math.floor(diff / hour) + ' 小时前'
  if (diff < 7 * day) return Math.floor(diff / day) + ' 天前'
  return String(t).replace('T', ' ').slice(0, 10)
}

const fetchRecent = async () => {
  recentLoading.value = true
  try {
    // 首页只需要基础字段，不返回结果明细，减小响应体
    const res = await getUserTasks({ current: 1, size: 20, includeResults: false })
    const sevenDays = 7 * 24 * 3600 * 1000
    const cur = Date.now()
    recentTasks.value = ((res && res.records) || [])
      .filter((r) => {
        const d = parseDate(r.createTime)
        return d && cur - d.getTime() <= sevenDays
      })
      .slice(0, 6)
  } catch (e) {
    recentTasks.value = []
  } finally {
    recentLoading.value = false
  }
}

// 再次生成：按任务 module/taskType 回到对应工具并回填参数
const regenTask = (row) => {
  if (navigateToTaskTool(router, row)) return
  router.push({
    path: '/generate',
    query: {
      platform: row.platform || '',
      brand: row.brand || '',
      hotTopic: row.hotTopic || '',
      userPrompt: row.userPrompt || ''
    }
  })
}

/* ---------- 6. 平台动态 ---------- */
const platformUpdates = ref([
  {
    id: 1,
    icon: '🎬',
    type: '新功能',
    title: '短视频工作室支持镜头级微调',
    summary: '重新生成关键帧或分镜视频时可输入微调 prompt，例如"背景换成暖色客厅""镜头缓慢推进"，调整更可控。',
    time: '2026-11-21 10:00',
    route: '/video-agent',
    isNew: true
  },
  {
    id: 2,
    icon: '✨',
    type: '优化',
    title: '成片去水印与关键帧文字优化',
    summary: '关闭视频平台 AI 水印；关键帧与视频提示词增加文字控制，画面不再生成乱码文字。',
    time: '2026-11-20 16:30',
    route: '/video-agent',
    isNew: true
  },
  {
    id: 3,
    icon: '🧪',
    type: '新功能',
    title: '体验模式支持指定用户不限次',
    summary: '管理后台可单独为指定账号取消体验限额，演示与内测更方便。',
    time: '2026-11-19 15:00',
    route: ''
  },
  {
    id: 4,
    icon: '🔒',
    type: '优化',
    title: '商品参考图一致性增强',
    summary: '商品出镜镜头自动锁定商品参考图，不支持参考图的模型自动切换，前后镜头商品保持一致。',
    time: '2026-11-18 14:00',
    route: '/video-agent'
  },
  {
    id: 5,
    icon: '🛍️',
    type: '新功能',
    title: '电商商品图工具矩阵上线',
    summary: '商品套图、白底图、换背景、多视角、详情页、A+详情、服饰穿搭与爆款复刻全部开放。',
    time: '2026-11-12 10:00',
    route: '/ecommerce-product-set',
    isNew: true
  },
  {
    id: 6,
    icon: '🎁',
    type: '活动',
    title: '11 月新用户注册即送 500 积分',
    summary: '完成首次生成再赠 200 积分，11 月 30 日前注册有效，名额有限先到先得。',
    time: '2026-11-05 09:00',
    route: '/credits'
  },
  {
    id: 7,
    icon: '🎥',
    type: '新功能',
    title: 'AI 短视频工作室正式上线',
    summary: '分镜脚本 → 关键帧 → 分镜视频 → 一键合成，四步生成可直接发布的竖屏短片。',
    time: '2026-10-28 10:00',
    route: '/video-agent'
  },
  {
    id: 8,
    icon: '🗂️',
    type: '系统更新',
    title: 'AI 服务商与模型可后台扩展',
    summary: '管理后台支持新增服务商与模型，用户端模型名称更友好，无需发版即可接入。',
    time: '2026-10-20 15:00',
    route: ''
  },
  {
    id: 9,
    icon: '🔐',
    type: '公告',
    title: '数据安全策略升级',
    summary: '全面启用传输加密与访问审计，你的创作数据更安全了。',
    time: '2026-10-08 11:00',
    route: ''
  }
])
const updateTypeMeta = {
  新功能: { color: '#b89042', bg: 'rgba(212, 168, 87, 0.14)' },
  优化: { color: '#3f8f6b', bg: 'rgba(63, 143, 107, 0.12)' },
  活动: { color: '#c97b3a', bg: 'rgba(201, 123, 58, 0.12)' },
  公告: { color: '#8a5a2b', bg: 'rgba(138, 90, 43, 0.1)' },
  系统更新: { color: '#a8742f', bg: 'rgba(168, 116, 47, 0.12)' }
}
const updateTypeColor = (t) => (updateTypeMeta[t] || {}).color || '#b89042'
const updateTypeBg = (t) => (updateTypeMeta[t] || {}).bg || 'rgba(212, 168, 87, 0.14)'
const updateClick = (u) => {
  if (u.route) router.push(u.route)
}

onMounted(() => {
  if (!authStore.isLoggedIn) return
  // 概览与最近使用并行加载，不再等待用户信息串行请求
  fetchStats()
  fetchRecent()
  if (!authStore.userInfo) {
    authStore.fetchMe().catch(() => {})
  }
})

// 游客在首页通过弹窗登录后组件不会重新挂载，需要监听登录态重新拉取数据
watch(
  () => authStore.isLoggedIn,
  (loggedIn) => {
    if (!loggedIn) return
    fetchStats()
    fetchRecent()
    if (!authStore.userInfo) {
      authStore.fetchMe().catch(() => {})
    }
  }
)
</script>

<template>
  <div class="home-page">
    <div class="page-inner">
      <!-- 1. 顶部欢迎区 -->
      <section class="welcome">
        <div class="welcome-text">
          <h1 class="welcome-title">
            {{ greeting }}，{{ nickname }}
            <span class="wave">👋</span>
          </h1>
          <p class="welcome-sub">今天是 {{ todayText }}，开启你的高效创作之旅</p>
        </div>
        <div class="welcome-deco">
          <span class="deco-orb orb-1"></span>
          <span class="deco-orb orb-2"></span>
        </div>
      </section>

      <!-- 1.4 新手引导（登录后展示，可关闭） -->
      <OnboardingGuide />

      <!-- 1.5 Banner 轮播 -->
      <section v-if="banners.length > 0" class="banner-section">
        <el-carousel
          height="200px"
          :indicator-position="banners.length > 1 ? 'outside' : 'none'"
          :arrow="banners.length > 1 ? 'hover' : 'never'"
          :autoplay="banners.length > 1"
          :interval="5000"
          trigger="click"
        >
          <el-carousel-item v-for="b in banners" :key="b.id">
            <div class="banner-card" :style="{ background: b.gradient }" @click="goBanner(b)">
              <div class="banner-content">
                <span class="banner-tag">{{ b.tag }}</span>
                <h3 class="banner-title">{{ b.title }}</h3>
                <p class="banner-desc">{{ b.desc }}</p>
                <span class="banner-cta">{{ b.cta }} →</span>
              </div>
              <div class="banner-deco">
                <span class="banner-orb"></span>
              </div>
            </div>
          </el-carousel-item>
        </el-carousel>
      </section>

      <!-- 2. 用量概览卡片 -->
      <section v-if="authStore.isLoggedIn" class="stats-grid">
        <div class="stat-card stat-points">
          <div class="stat-icon" style="--ic: #d4a857">
            <el-icon><Coin /></el-icon>
          </div>
          <div class="stat-body">
            <span class="stat-label">积分余额</span>
            <span v-if="statsLoading" class="sk-bar" style="width: 88px"></span>
            <span v-else class="stat-value">{{ points ?? '--' }}</span>
          </div>
          <el-button class="stat-recharge-btn" size="small" type="primary" @click="goCredits"
            >充值</el-button
          >
        </div>

        <div class="stat-card">
          <div class="stat-icon" style="--ic: #c97b3a">
            <el-icon><TrendCharts /></el-icon>
          </div>
          <div class="stat-body">
            <span class="stat-label">本月消耗</span>
            <span v-if="statsLoading" class="sk-bar" style="width: 88px"></span>
            <span v-else class="stat-value">{{ monthConsumed }}</span>
          </div>
        </div>

        <div class="stat-card">
          <div class="stat-icon" style="--ic: #b89042">
            <el-icon><Document /></el-icon>
          </div>
          <div class="stat-body">
            <span class="stat-label">任务总数</span>
            <span v-if="statsLoading" class="sk-bar" style="width: 88px"></span>
            <span v-else class="stat-value">{{ taskTotal }}</span>
          </div>
        </div>

        <div class="stat-card">
          <div class="stat-icon" style="--ic: #a8742f">
            <el-icon><CircleCheck /></el-icon>
          </div>
          <div class="stat-body">
            <span class="stat-label">任务成功率</span>
            <span v-if="statsLoading" class="sk-bar" style="width: 88px"></span>
            <span v-else class="stat-value">{{ successRate }}%</span>
          </div>
        </div>
      </section>

      <!-- 2.5 会员权益摘要 -->
      <section v-if="authStore.isLoggedIn" class="membership-summary">
        <div class="ms-card">
          <div class="ms-head">
            <span class="ms-level-badge" :class="`ms-level-${membershipLevel}`"
              >{{ levelName }} 会员</span
            >
            <span class="ms-head-label">当前会员权益</span>
            <el-button
              v-if="membershipLevel < 4"
              class="ms-upgrade-btn"
              size="small"
              type="primary"
              plain
              @click="goUpgrade"
              >升级解锁更多权益</el-button
            >
          </div>
          <div class="ms-stats">
            <div class="ms-stat">
              <span class="ms-stat-value">{{ statsLoading ? '--' : featureCount }}</span>
              <span class="ms-stat-label">项功能</span>
            </div>
            <div class="ms-stat">
              <span class="ms-stat-value">{{ statsLoading ? '--' : modelCount }}</span>
              <span class="ms-stat-label">个模型</span>
            </div>
            <div class="ms-stat">
              <span class="ms-stat-value">{{ statsLoading ? '--' : discountText }}</span>
              <span class="ms-stat-label">积分折扣</span>
            </div>
            <div class="ms-stat">
              <span class="ms-stat-value">{{ statsLoading ? '--' : monthlyCredits }}</span>
              <span class="ms-stat-label">积分/月</span>
            </div>
          </div>
        </div>
      </section>

      <!-- 3. 常用应用快捷入口 -->
      <section class="block">
        <div class="block-header">
          <div class="block-heading">
            <h2 class="block-title">常用应用</h2>
            <span class="block-sub">按场景归类，快速进入创作工具</span>
          </div>
          <router-link to="/market" class="block-link">应用市场 →</router-link>
        </div>
        <div class="app-filters">
          <button
            v-for="c in appCategories"
            :key="c.key"
            class="filter-chip"
            :class="{ active: activeAppCategory === c.key }"
            @click="activeAppCategory = c.key"
          >
            {{ c.label }}
          </button>
        </div>
        <div class="apps-grid">
          <div v-for="app in visibleApps" :key="app.name" class="app-card" @click="handleAppClick(app)">
            <div class="app-icon" :style="{ background: app.color }">
              <el-icon><component :is="app.icon" /></el-icon>
            </div>
            <div class="app-meta">
              <span class="app-name">
                {{ app.name }}
                <span v-if="app.isNew" class="app-new">NEW</span>
              </span>
              <span class="app-desc">{{ app.desc }}</span>
            </div>
            <span class="app-arrow">↗</span>
          </div>
        </div>
      </section>

      <!-- 4. 11 月推荐场景 -->
      <section class="block">
        <div class="block-header">
          <div class="block-heading">
            <h2 class="block-title">11 月推荐场景</h2>
            <span class="block-sub">大促返场与年终创作精选</span>
          </div>
        </div>
        <div class="scenario-scroll">
          <div
            v-for="s in scenarios"
            :key="s.id"
            class="scenario-card"
            :style="{ background: s.gradient }"
            @click="goScenario(s)"
          >
            <div class="scenario-top">
              <span class="scenario-icon">{{ s.icon }}</span>
              <span class="scenario-tag">{{ s.tag }}</span>
            </div>
            <div class="scenario-title">{{ s.title }}</div>
            <div class="scenario-desc">{{ s.desc }}</div>
            <div class="scenario-foot">
              <span class="scenario-platform">{{ s.platform }}</span>
              <span class="scenario-cta">去生成 →</span>
            </div>
          </div>
        </div>
      </section>

      <div class="workbench-grid">
        <!-- 5. 最近使用列表 -->
        <section class="block">
          <div class="block-header">
            <h2 class="block-title">最近使用</h2>
            <router-link to="/history" class="block-link">查看全部 →</router-link>
          </div>
        <div v-loading="recentLoading" class="recent-list">
          <div v-if="!recentLoading && recentTasks.length === 0" class="recent-empty">
            <div class="empty-illus">
              <svg viewBox="0 0 120 120" width="88" height="88" fill="none">
                <rect x="22" y="32" width="76" height="56" rx="10" fill="#faf2dd" />
                <rect x="34" y="46" width="28" height="6" rx="3" fill="#f0dfb0" />
                <rect x="34" y="60" width="52" height="6" rx="3" fill="#f5e8c5" />
                <rect x="34" y="72" width="44" height="6" rx="3" fill="#f5e8c5" />
                <circle cx="88" cy="40" r="9" fill="#D4A857" opacity="0.85" />
                <path
                  d="M84 40l2.5 2.5 4.5-5.5"
                  stroke="#fff"
                  stroke-width="2"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                />
              </svg>
            </div>
            <p class="empty-title">近 7 天暂无任务</p>
            <p class="empty-desc">去生成你的第一条内容吧</p>
            <el-button type="primary" size="small" @click="router.push('/generate')"
              >立即生成</el-button
            >
          </div>

          <div v-for="row in recentTasks" :key="row.id" class="recent-item">
            <div class="recent-icon" :style="{ background: platformColor(recentTaskPlatform(row)) }">
              {{ platformShort(recentTaskPlatform(row)) }}
            </div>
            <div class="recent-main">
              <div class="recent-top">
                <span class="recent-platform">{{ recentTaskPlatform(row) }}</span>
                <span class="recent-status" :class="statusClass(row.status)">
                  <span class="status-dot"></span>{{ statusLabel(row.status) }}
                </span>
              </div>
              <div class="recent-brand">{{ recentTaskName(row) }}</div>
              <div class="recent-time">{{ formatRelative(row.createTime) }}</div>
            </div>
            <el-button
              class="recent-regen"
              size="small"
              type="primary"
              plain
              @click="regenTask(row)"
              >再次生成</el-button
            >
          </div>
        </div>
        </section>

        <!-- 6. 平台动态 -->
        <section class="block">
          <div class="block-header">
            <h2 class="block-title">平台动态</h2>
            <span class="block-sub">11 月功能更新一览</span>
          </div>
          <div v-if="platformUpdates.length === 0" class="news-empty">
            <el-icon class="news-empty-icon"><BellFilled /></el-icon>
            <p class="news-empty-text">暂无动态</p>
          </div>
          <div v-else class="news-timeline">
            <div
              v-for="(u, i) in platformUpdates"
              :key="u.id"
              class="news-item"
              :class="{ 'is-last': i === platformUpdates.length - 1, 'is-clickable': u.route }"
              @click="updateClick(u)"
            >
              <div class="news-axis">
                <span class="news-dot" :style="{ background: updateTypeColor(u.type) }"></span>
                <span v-if="i !== platformUpdates.length - 1" class="news-line"></span>
              </div>
              <div class="news-content">
                <div class="news-head">
                  <span
                    class="news-tag"
                    :style="{ color: updateTypeColor(u.type), background: updateTypeBg(u.type) }"
                    >{{ u.type }}</span
                  >
                  <span class="news-time">{{ u.time }}</span>
                  <span v-if="u.isNew" class="news-new">NEW</span>
                </div>
                <div class="news-title">
                  <span class="news-icon">{{ u.icon }}</span>
                  <span class="news-title-text">{{ u.title }}</span>
                </div>
                <div class="news-summary">{{ u.summary }}</div>
              </div>
            </div>
          </div>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
.home-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 68px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

.page-inner {
  max-width: 1200px;
  margin: 0 auto;
}

/* ---------- 欢迎区 ---------- */
.welcome {
  position: relative;
  overflow: hidden;
  border-radius: 18px;
  padding: 28px 32px;
  margin-bottom: 24px;
  background: linear-gradient(135deg, rgba(212, 168, 87, 0.12), rgba(184, 144, 66, 0.05));
  border: 1px solid rgba(212, 168, 87, 0.22);
  animation: fadeInUp 0.5s ease both;
}

.welcome-text {
  position: relative;
  z-index: 1;
}

.welcome-title {
  font-family: var(--ds-font-display);
  font-size: 26px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 6px;
  letter-spacing: -0.01em;
}

.wave {
  display: inline-block;
  transform-origin: 70% 70%;
  animation: wave 2.4s ease-in-out infinite;
  filter: sepia(0.55) saturate(1.6) hue-rotate(-15deg) brightness(0.95);
}

@keyframes wave {
  0%,
  60%,
  100% {
    transform: rotate(0deg);
  }
  15% {
    transform: rotate(14deg);
  }
  30% {
    transform: rotate(-8deg);
  }
  45% {
    transform: rotate(10deg);
  }
}

.welcome-sub {
  font-size: 14px;
  color: var(--ds-text-secondary);
  margin: 0;
}

.welcome-deco {
  position: absolute;
  top: 0;
  right: 0;
  width: 260px;
  height: 100%;
  pointer-events: none;
}

.deco-orb {
  position: absolute;
  border-radius: 50%;
  filter: blur(28px);
  opacity: 0.55;
}

.orb-1 {
  width: 140px;
  height: 140px;
  top: -40px;
  right: 20px;
  background: radial-gradient(circle, var(--ds-primary), transparent 70%);
}

.orb-2 {
  width: 110px;
  height: 110px;
  bottom: -40px;
  right: 90px;
  background: radial-gradient(circle, var(--ds-primary-light), transparent 70%);
}

/* ---------- Banner 轮播 ---------- */
.banner-section {
  margin-bottom: 32px;
  animation: fadeInUp 0.5s ease 0.04s both;
  border-radius: 18px;
  overflow: hidden;
}
.banner-section :deep(.el-carousel__indicators--outside) {
  margin-top: 10px;
}
.banner-section :deep(.el-carousel__button) {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: rgba(26, 24, 20, 0.25);
  opacity: 1;
  transition: all 0.25s ease;
}
.banner-section :deep(.is-active .el-carousel__button) {
  width: 22px;
  border-radius: 4px;
  background: var(--ds-primary, #d4a857);
}
.banner-card {
  position: relative;
  height: 100%;
  border-radius: 18px;
  overflow: hidden;
  cursor: pointer;
  display: flex;
  align-items: center;
  padding: 0 40px;
}
.banner-content {
  position: relative;
  z-index: 1;
  max-width: 70%;
  color: #fff;
}
.banner-tag {
  display: inline-block;
  padding: 3px 10px;
  font-size: 12px;
  font-weight: 600;
  color: #fff;
  background: rgba(255, 255, 255, 0.22);
  border-radius: 10px;
  margin-bottom: 12px;
  backdrop-filter: blur(4px);
}
.banner-title {
  font-family: var(--ds-font-display);
  font-size: 26px;
  font-weight: 700;
  margin: 0 0 8px;
  letter-spacing: -0.01em;
  line-height: 1.2;
}
.banner-desc {
  font-size: 14px;
  line-height: 1.6;
  margin: 0 0 14px;
  opacity: 0.92;
}
.banner-cta {
  display: inline-flex;
  align-items: center;
  font-size: 14px;
  font-weight: 600;
  color: #fff;
  padding: 6px 16px;
  background: rgba(255, 255, 255, 0.18);
  border-radius: 8px;
  backdrop-filter: blur(4px);
  transition: all 0.2s ease;
}
.banner-card:hover .banner-cta {
  background: rgba(255, 255, 255, 0.32);
}
.banner-deco {
  position: absolute;
  top: 0;
  right: 0;
  width: 280px;
  height: 100%;
  pointer-events: none;
}
.banner-orb {
  position: absolute;
  width: 180px;
  height: 180px;
  top: -50px;
  right: 40px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(255, 255, 255, 0.28), transparent 70%);
  filter: blur(20px);
}

/* ---------- 用量概览 ---------- */
.stats-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  margin-bottom: 32px;
  animation: fadeInUp 0.5s ease 0.08s both;
}

.stat-card {
  position: relative;
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 20px 22px;
  background: var(--ds-bg);
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  box-shadow: 0 2px 8px rgba(26, 24, 20, 0.06);
  transition: var(--ds-transition);
  overflow: hidden;
}

.stat-card:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow-hover);
  transform: translateY(-2px);
}

.stat-icon {
  flex-shrink: 0;
  width: 44px;
  height: 44px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  background: color-mix(in srgb, var(--ic) 16%, transparent);
  font-size: 20px;
}

.stat-icon :deep(svg) {
  color: var(--ic);
}

.stat-body {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.stat-label {
  font-family: var(--ds-font-mono);
  font-size: 11px;
  color: var(--ds-text-tertiary);
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.08em;
}

.stat-value {
  font-family: var(--ds-font-display);
  font-size: 24px;
  font-weight: 700;
  color: var(--ds-text);
  line-height: 1.2;
}

.stat-points .stat-value {
  color: var(--ds-primary-dark);
}

.stat-points {
  position: relative;
}

.stat-recharge-btn {
  margin-left: auto;
  flex-shrink: 0;
  border-radius: 8px;
  font-weight: 600;
}

.sk-bar {
  display: inline-block;
  height: 22px;
  border-radius: 6px;
  background: linear-gradient(90deg, #faf2dd 25%, #f0dfb0 37%, #faf2dd 63%);
  background-size: 800px 100%;
  animation: shimmer 1.4s infinite linear;
}

@keyframes shimmer {
  0% {
    background-position: -400px 0;
  }
  100% {
    background-position: 400px 0;
  }
}

/* ---------- 会员权益摘要 ---------- */
.membership-summary {
  margin-bottom: 32px;
  animation: fadeInUp 0.5s ease 0.12s both;
}

.ms-card {
  position: relative;
  padding: 22px 26px;
  background: linear-gradient(135deg, rgba(212, 168, 87, 0.1), rgba(184, 144, 66, 0.04));
  border: 1px solid rgba(212, 168, 87, 0.28);
  border-radius: 14px;
  box-shadow: 0 2px 8px rgba(26, 24, 20, 0.06);
  overflow: hidden;
  transition: var(--ds-transition);
}

.ms-card:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow-hover);
  transform: translateY(-2px);
}

.ms-head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 18px;
  flex-wrap: wrap;
}

.ms-level-badge {
  display: inline-flex;
  align-items: center;
  padding: 5px 14px;
  font-family: var(--ds-font-display);
  font-size: 14px;
  font-weight: 700;
  border-radius: 999px;
  color: #fff;
  background: linear-gradient(135deg, #b89042, #8a5a2b);
  box-shadow: 0 4px 12px -4px rgba(184, 144, 66, 0.5);
}

.ms-level-badge.ms-level-1 {
  background: linear-gradient(135deg, #9ca3af, #6b7280);
}

.ms-level-badge.ms-level-2 {
  background: linear-gradient(135deg, #d4a857, #a8742f);
}

.ms-level-badge.ms-level-3 {
  background: linear-gradient(135deg, #c97b3a, #8a4a2b);
}

.ms-level-badge.ms-level-4 {
  background: linear-gradient(135deg, #1a1814, #3d3528);
  color: var(--ds-primary);
}

.ms-head-label {
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.ms-upgrade-btn {
  margin-left: auto;
  border-radius: 8px !important;
  font-weight: 600;
  flex-shrink: 0;
}

.ms-stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}

.ms-stat {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 14px 16px;
  background: var(--ds-bg);
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  transition: var(--ds-transition);
}

.ms-stat:hover {
  border-color: var(--ds-primary);
  transform: translateY(-1px);
}

.ms-stat-value {
  font-family: var(--ds-font-display);
  font-size: 22px;
  font-weight: 700;
  color: var(--ds-primary-dark);
  line-height: 1.2;
}

.ms-stat-label {
  font-family: var(--ds-font-mono);
  font-size: 11px;
  color: var(--ds-text-tertiary);
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.06em;
}

/* ---------- 区块通用 ---------- */
.block {
  margin-bottom: 32px;
  animation: fadeInUp 0.5s ease 0.16s both;
}

.block:last-child {
  margin-bottom: 0;
}

.block-header {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 16px;
  flex-wrap: wrap;
  gap: 8px;
}

.block-heading {
  display: flex;
  align-items: baseline;
  gap: 12px;
  flex-wrap: wrap;
}

.block-title {
  font-family: var(--ds-font-display);
  font-size: 18px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0;
}

.block-sub {
  font-size: 13px;
  color: var(--ds-text-tertiary);
}

.block-link {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-primary);
  transition: var(--ds-transition);
}

.block-link:hover {
  color: var(--ds-primary-light);
}

/* ---------- 最近使用 + 平台动态 双栏 ---------- */
.workbench-grid {
  display: grid;
  grid-template-columns: minmax(0, 0.95fr) minmax(0, 1.05fr);
  gap: 24px;
  align-items: start;
  animation: fadeInUp 0.5s ease 0.16s both;
}

.workbench-grid .block {
  margin-bottom: 0;
  animation: none;
}

/* ---------- 常用应用 ---------- */
.app-filters {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}

.filter-chip {
  padding: 6px 14px;
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  background: var(--ds-bg);
  border: 1px solid var(--ds-border);
  border-radius: 999px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.filter-chip:hover {
  color: var(--ds-primary-dark);
  border-color: var(--ds-primary);
}

.filter-chip.active {
  color: #fff;
  background: linear-gradient(135deg, var(--ds-primary, #d4a857), #a8742f);
  border-color: transparent;
  box-shadow: 0 4px 12px -6px rgba(168, 116, 47, 0.6);
}

.apps-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}

.app-card {
  position: relative;
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 18px 20px;
  background: var(--ds-bg);
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  box-shadow: 0 2px 8px rgba(26, 24, 20, 0.06);
  cursor: pointer;
  transition: var(--ds-transition);
  overflow: hidden;
}

.app-card:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow-hover);
  transform: translateY(-2px);
}

.app-icon {
  flex-shrink: 0;
  width: 42px;
  height: 42px;
  border-radius: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 20px;
  box-shadow: 0 6px 16px -8px rgba(0, 0, 0, 0.3);
}

.app-meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.app-name {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
}

.app-new {
  flex-shrink: 0;
  font-family: var(--ds-font-mono);
  font-size: 9px;
  font-weight: 700;
  letter-spacing: 0.04em;
  color: #fff;
  background: linear-gradient(135deg, #d4a857, #c97b3a);
  padding: 1px 5px;
  border-radius: 5px;
  line-height: 1.4;
}

.app-desc {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.app-arrow {
  margin-left: auto;
  color: var(--ds-text-tertiary);
  font-size: 16px;
}

/* ---------- 推荐场景 ---------- */
.scenario-scroll {
  display: flex;
  gap: 16px;
  overflow-x: auto;
  padding: 4px 4px 12px;
  scroll-snap-type: x mandatory;
  scrollbar-width: thin;
}

.scenario-scroll::-webkit-scrollbar {
  height: 6px;
}

.scenario-scroll::-webkit-scrollbar-thumb {
  background: rgba(212, 168, 87, 0.25);
  border-radius: 3px;
}

.scenario-card {
  flex: 0 0 280px;
  scroll-snap-align: start;
  padding: 20px 22px;
  border-radius: 14px;
  color: #fff;
  cursor: pointer;
  transition: var(--ds-transition);
  display: flex;
  flex-direction: column;
  min-height: 168px;
}

.scenario-card:hover {
  transform: translateY(-3px);
  box-shadow: 0 16px 40px -14px rgba(26, 24, 20, 0.35);
}

.scenario-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.scenario-icon {
  font-size: 26px;
}

.scenario-tag {
  font-size: 11px;
  font-weight: 600;
  color: #fff;
  background: rgba(255, 255, 255, 0.22);
  padding: 3px 10px;
  border-radius: 999px;
  backdrop-filter: blur(4px);
}

.scenario-title {
  font-family: var(--ds-font-display);
  font-size: 18px;
  font-weight: 700;
  margin-bottom: 6px;
}

.scenario-desc {
  font-size: 13px;
  line-height: 1.6;
  opacity: 0.92;
  flex: 1;
}

.scenario-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid rgba(255, 255, 255, 0.2);
}

.scenario-platform {
  font-size: 12px;
  opacity: 0.85;
}

.scenario-cta {
  font-size: 13px;
  font-weight: 600;
}

/* ---------- 最近使用 ---------- */
.recent-list {
  min-height: 160px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.recent-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 36px 24px;
  background: var(--ds-bg);
  border: 1px dashed var(--ds-border-strong);
  border-radius: 12px;
  text-align: center;
}

.empty-illus {
  margin-bottom: 4px;
}

.empty-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  margin: 0;
}

.empty-desc {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0 0 8px;
}

.recent-item {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px 18px;
  background: var(--ds-bg);
  border: 1px solid var(--ds-border);
  border-radius: 12px;
  box-shadow: 0 2px 8px rgba(26, 24, 20, 0.06);
  transition: var(--ds-transition);
}

.recent-item:hover {
  border-color: var(--ds-primary);
  box-shadow: var(--ds-shadow-hover);
  transform: translateY(-1px);
}

.recent-icon {
  flex-shrink: 0;
  width: 40px;
  height: 40px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 14px;
  font-weight: 700;
}

.recent-main {
  flex: 1;
  min-width: 0;
}

.recent-top {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 4px;
}

.recent-platform {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-primary-dark);
  background: rgba(212, 168, 87, 0.14);
  padding: 2px 8px;
  border-radius: 6px;
}

.recent-status {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  font-weight: 500;
}

.status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}

.recent-status.pending {
  color: #909399;
}
.recent-status.pending .status-dot {
  background: #909399;
}
.recent-status.running {
  color: #e6a23c;
}
.recent-status.running .status-dot {
  background: #e6a23c;
}
.recent-status.success {
  color: #52c41a;
}
.recent-status.success .status-dot {
  background: #52c41a;
}
.recent-status.failed {
  color: #f56c6c;
}
.recent-status.failed .status-dot {
  background: #f56c6c;
}

.recent-brand {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  margin-bottom: 2px;
}

.recent-time {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.recent-regen {
  flex-shrink: 0;
}

/* ---------- 平台动态 时间线 ---------- */
.news-timeline {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.news-item {
  display: flex;
  gap: 16px;
  padding: 4px 0;
  transition: var(--ds-transition);
}

.news-item.is-clickable {
  cursor: pointer;
}

.news-item.is-clickable .news-content {
  border-radius: 12px;
  padding: 14px 18px;
  margin: -14px -18px -14px -18px;
}

.news-item.is-clickable:hover .news-content {
  background: var(--ds-bg-page);
}

.news-axis {
  position: relative;
  flex-shrink: 0;
  width: 12px;
  display: flex;
  flex-direction: column;
  align-items: center;
  padding-top: 6px;
}

.news-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  flex-shrink: 0;
  box-shadow: 0 0 0 3px var(--ds-bg-elevated);
  z-index: 1;
}

.news-line {
  width: 2px;
  flex: 1;
  margin-top: 4px;
  background: var(--ds-border);
}

.news-content {
  flex: 1;
  min-width: 0;
  padding-bottom: 18px;
}

.news-item.is-last .news-content {
  padding-bottom: 0;
}

.news-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 6px;
}

.news-tag {
  font-size: 11px;
  font-weight: 600;
  padding: 2px 10px;
  border-radius: 999px;
  flex-shrink: 0;
}

.news-new {
  flex-shrink: 0;
  font-family: var(--ds-font-mono);
  font-size: 9px;
  font-weight: 700;
  letter-spacing: 0.04em;
  color: #fff;
  background: linear-gradient(135deg, #d4a857, #c97b3a);
  padding: 1px 6px;
  border-radius: 5px;
  line-height: 1.4;
}

.news-time {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.news-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 4px;
}

.news-icon {
  flex-shrink: 0;
  font-size: 18px;
  line-height: 1;
}

.news-title-text {
  flex: 1;
  min-width: 0;
}

.news-summary {
  font-size: 13px;
  line-height: 1.6;
  color: var(--ds-text-secondary);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.news-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 48px 24px;
  background: var(--ds-bg);
  border: 1px dashed var(--ds-border-strong);
  border-radius: 12px;
  text-align: center;
}

.news-empty-icon {
  font-size: 36px;
  color: var(--ds-text-tertiary);
}

.news-empty-text {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  margin: 0;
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

@media (max-width: 1100px) {
  .apps-grid {
    grid-template-columns: repeat(3, 1fr);
  }
}

@media (max-width: 960px) {
  .stats-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  .ms-stats {
    grid-template-columns: repeat(2, 1fr);
  }
  .apps-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  .workbench-grid {
    grid-template-columns: 1fr;
    gap: 32px;
  }
}

@media (max-width: 600px) {
  .home-page {
    padding: 20px 16px 60px;
  }
  .stats-grid {
    grid-template-columns: 1fr;
  }
  .ms-stats {
    grid-template-columns: 1fr;
  }
  .apps-grid {
    grid-template-columns: 1fr;
  }
  .welcome-title {
    font-size: 22px;
  }
  .welcome-deco {
    display: none;
  }
}
</style>
