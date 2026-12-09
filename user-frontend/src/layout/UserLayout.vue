<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, Menu, Close } from '@element-plus/icons-vue'
import {
  EditPen,
  VideoPlay,
  Microphone,
  Picture,
  Document,
  Memo,
  Files,
  ChatDotRound,
  DataAnalysis,
  SetUp,
  Cpu,
  View,
  RefreshRight,
  Goods,
  Trophy,
  Tickets,
  QuestionFilled,
  List,
  Coin,
  User,
  Search,
  MagicStick,
  ChatLineSquare,
  Connection,
  Calendar,
  Lock,
  Brush,
  ChatLineRound,
  Avatar,
  TrendCharts,
  CollectionTag,
  Bell
} from '@element-plus/icons-vue'
import { useAuthStore } from '../store/auth'
import { getPoints } from '../api/generate'
import { getNotifications, getUnreadCount, markNotificationRead } from '../api/notification'
import { useBreakpoint } from '../composables/useBreakpoint'
import AuthModal from '../components/AuthModal.vue'
import QuickSidebar from '../components/QuickSidebar.vue'
import InfoSidebar from '../components/InfoSidebar.vue'
import TemplatePrefillBar from '../components/TemplatePrefillBar.vue'

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()

/* ---------- 移动端响应式 ---------- */
const { isMobile } = useBreakpoint()
const mobileMenuVisible = ref(false)
const expandedMobileGroups = ref({})
const toggleMobileGroup = (key) => {
  expandedMobileGroups.value[key] = !expandedMobileGroups.value[key]
}
const openLogin = () => {
  mobileMenuVisible.value = false
  authStore.openAuthModal('login')
}

/* ---------- 积分 ---------- */
const points = ref(null)
const fetchPoints = async () => {
  try {
    const pts = await getPoints()
    points.value = pts
  } catch (e) {
    points.value = null
  }
}

/* ---------- A5 通知中心 ---------- */
const unreadCount = ref(0)
const recentNotifications = ref([])
const notifyPopoverVisible = ref(false)
let notifyTimer = null
// 登录态可能在布局挂载后变化（首页弹窗登录/退出），轮询统一由 start/stop 管理
const startNotifyPolling = () => {
  if (notifyTimer) return
  notifyTimer = setInterval(fetchUnreadCount, 60000)
}
const stopNotifyPolling = () => {
  if (!notifyTimer) return
  clearInterval(notifyTimer)
  notifyTimer = null
}
const fetchUnreadCount = async () => {
  if (!authStore.isLoggedIn) return
  try {
    unreadCount.value = await getUnreadCount()
  } catch (e) {
    unreadCount.value = 0
  }
}
const fetchRecentNotifications = async () => {
  try {
    const data = await getNotifications({ pageNum: 1, pageSize: 5, isRead: 0 })
    recentNotifications.value = data.records || []
  } catch (e) {
    recentNotifications.value = []
  }
}
const onNotifyPopoverShow = () => {
  fetchRecentNotifications()
}
const handleNotifyRead = async (row) => {
  try {
    await markNotificationRead(row.id)
    row.isRead = 1
    unreadCount.value = Math.max(0, unreadCount.value - 1)
  } catch (e) {}
}
const closeNotifyPopover = () => {
  notifyPopoverVisible.value = false
}

onMounted(async () => {
  // 消息中心标记已读后同步刷新顶栏角标（游客登录后同样生效）
  window.addEventListener('notification:changed', fetchUnreadCount)
  if (authStore.isLoggedIn) {
    if (!authStore.userInfo) {
      try {
        await authStore.fetchMe()
      } catch (e) {}
    }
    // 加载功能权限码（供 useFeaturePermission.requireFeature 校验）
    if (!authStore.featurePermissions || authStore.featurePermissions.length === 0) {
      try {
        await authStore.fetchFeaturePermissions()
      } catch (e) {}
    }
    // 加载可用平台列表（供 Generate.vue/History.vue 渲染平台卡片）
    if (!authStore.platformPermissions || authStore.platformPermissions.length === 0) {
      try {
        await authStore.fetchPlatformPermissions()
      } catch (e) {}
    }
    fetchPoints()
    fetchUnreadCount()
    startNotifyPolling()
  }
})

// 登录/退出后同步启停未读轮询与积分
watch(
  () => authStore.isLoggedIn,
  async (loggedIn) => {
    if (loggedIn) {
      if (!authStore.userInfo) {
        try {
          await authStore.fetchMe()
        } catch (e) {}
      }
      if (!authStore.platformPermissions || authStore.platformPermissions.length === 0) {
        try {
          await authStore.fetchPlatformPermissions()
        } catch (e) {}
      }
      fetchPoints()
      fetchUnreadCount()
      startNotifyPolling()
    } else {
      stopNotifyPolling()
      unreadCount.value = 0
      recentNotifications.value = []
      notifyPopoverVisible.value = false
      points.value = null
    }
  }
)

onUnmounted(() => {
  stopNotifyPolling()
  window.removeEventListener('notification:changed', fetchUnreadCount)
})

/* ---------- 会员等级徽章 ---------- */
const levelText = computed(() => {
  const level = authStore.userInfo?.membershipLevel
  const map = { 1: '免费', 2: 'Pro', 3: 'Pro+', 4: 'Ultra' }
  return map[level] || '免费'
})
const levelTagType = computed(() => {
  const level = authStore.userInfo?.membershipLevel
  const map = { 1: 'info', 2: '', 3: 'warning', 4: 'success' }
  return map[level] || 'info'
})
const canUpgrade = computed(() => (authStore.userInfo?.membershipLevel || 1) < 4)
const goUpgrade = () => router.push('/membership/upgrade')

/* ---------- 导航分组数据 ---------- */
const menus = [
  {
    key: 'home',
    label: '工作台',
    to: '/home',
    routes: ['/home'],
    mega: null
  },
  {
    key: 'create',
    label: 'AI 创作',
    routes: [
      '/generate',
      '/xhs/studio',
      '/wechat/studio',
      '/video-script',
      '/voice',
      '/ai-agent',
      '/prompts-gallery',
      '/ai-image',
      '/ai-video',
      '/video-agent',
      '/ad-agent',
      '/document',
      '/canvas',
      '/ecommerce-product-set',
      '/ecommerce-aplus',
      '/ecommerce-wearing',
      '/ecommerce-hit-replica',
      '/ecommerce-detail-page',
      '/ecommerce-change-bg',
      '/ecommerce-white-bg',
      '/ecommerce-multi-view',
      '/workflows',
      '/hubs/visual',
      '/hubs/docs'
    ],
    mega: {
      columns: [
        {
          // 先通用创作工具，再平台独立工作台，避免同类入口混在一起层级不清
          label: '内容与平台',
          items: [
            { title: '一键工作流', desc: '选工作流 · 一次生成整套内容', icon: MagicStick, to: '/workflows/agent' },
            { title: '内容生成', desc: '通用多平台文案一键生成', icon: EditPen, to: '/generate' },
            { title: '视频脚本', desc: '分镜脚本自动生成', icon: VideoPlay, to: '/video-script' },
            {
              title: '提示词模板',
              desc: '精选模板快速复用',
              icon: ChatLineSquare,
              to: '/prompts-gallery'
            },
            {
              title: '小红书工作台',
              desc: '独立工作台 · 选题·写作·封面·质检·发布',
              icon: EditPen,
              to: '/xhs/studio'
            },
            {
              title: '公众号工作台',
              desc: '独立工作台 · 选题·写作·排版·发布',
              icon: ChatLineSquare,
              to: '/wechat/studio'
            }
          ]
        },
        {
          label: '视觉创作',
          items: [
            {
              title: '视觉创作台',
              desc: '图片/视频/动效/语音聚合',
              icon: Picture,
              to: '/hubs/visual'
            },
            {
              title: 'AI 配图',
              desc: '文生图 / 图生图',
              icon: Picture,
              to: '/ai-image',
              permission: 'user:ai_image'
            },
            {
              title: 'AI 视频',
              desc: 'AI 视频自动生成',
              icon: VideoPlay,
              to: '/ai-video',
              permission: 'user:ai_video'
            },
            {
              title: 'AI短视频工作室',
              desc: '脚本·首帧·视频·合成',
              icon: VideoPlay,
              to: '/video-agent',
              permission: 'user:ai_video'
            },
            { title: '广告 Agent', desc: '一键生成广告素材包', icon: MagicStick, to: '/ad-agent' },
            { title: 'Canvas动画', desc: '生成动效代码', icon: Brush, to: '/canvas/animate' },
            {
              title: '语音合成',
              desc: '自然拟真 TTS',
              icon: Microphone,
              to: '/voice/tts',
              permission: ['user:voice:tts', 'user:voice:tts_design', 'user:voice:tts_clone']
            },
            {
              title: '语音识别',
              desc: '录音/音频转文字',
              icon: Microphone,
              to: '/voice/asr',
              permission: 'user:voice:asr'
            },
            {
              title: '实时语音',
              desc: '说话即识别 · 对话播报',
              icon: Microphone,
              to: '/voice/realtime',
              permission: 'user:voice:asr'
            }
          ]
        },
        {
          label: '电商商品图',
          items: [
            {
              title: '商品套图',
              desc: '7张标准套图一键生成',
              icon: Goods,
              to: '/ecommerce-product-set',
              permission: 'user:ecommerce:product_set'
            },
            {
              title: '商品白底图',
              desc: '批量生成纯白底商品图',
              icon: View,
              to: '/ecommerce-white-bg',
              permission: 'user:ecommerce:white_bg'
            },
            {
              title: '商品换背景',
              desc: '商品不变，一键换背景',
              icon: Picture,
              to: '/ecommerce-change-bg',
              permission: 'user:ecommerce:change_bg'
            },
            {
              title: '商品多视角图',
              desc: '固定机位生成多视角图',
              icon: RefreshRight,
              to: '/ecommerce-multi-view',
              permission: 'user:ecommerce:multi_view'
            }
          ]
        },
        {
          label: '电商详情与场景',
          items: [
            {
              title: '电商详情页',
              desc: '多模块一键生成整套详情页',
              icon: Document,
              to: '/ecommerce-detail-page',
              permission: 'user:ecommerce:detail_page'
            },
            {
              title: 'A+详情',
              desc: '亚马逊A+详情页生成',
              icon: Document,
              to: '/ecommerce-aplus',
              permission: 'user:ecommerce:aplus'
            },
            {
              title: '服饰穿搭',
              desc: '模特穿戴图生成',
              icon: Avatar,
              to: '/ecommerce-wearing',
              permission: 'user:ecommerce:wearing'
            },
            {
              title: '爆款复刻',
              desc: '爆款风格AI复刻',
              icon: Picture,
              to: '/ecommerce-hit-replica',
              permission: 'user:ecommerce:replica'
            }
          ]
        },
        {
          label: '效率与智能',
          items: [
            {
              title: '文档中心',
              desc: '通用文档/技术文档聚合',
              icon: Document,
              to: '/hubs/docs'
            },
            {
              title: '工作流模板',
              desc: '把成功任务存为一键复用',
              icon: RefreshRight,
              to: '/workflows'
            },
            { title: '文档助手', desc: '文档智能撰写', icon: Document, to: '/office/document' },
            { title: '会议纪要', desc: '语音转纪要', icon: Memo, to: '/office/meeting' },
            { title: 'PPT 生成', desc: '大纲一键成稿', icon: Files, to: '/office/ppt' },
            {
              title: '技术文档',
              desc: '自动生成API文档',
              icon: ChatLineRound,
              to: '/document/generator'
            },
            {
              title: 'PRD生成器',
              desc: '需求文档自动生成',
              icon: ChatLineRound,
              to: '/product/prd'
            },
            {
              title: 'AI Agent',
              desc: '智能体对话与编排',
              icon: MagicStick,
              to: '/ai-agent',
              permission: 'aiagent:use'
            }
          ]
        }
      ]
    }
  },
  {
    key: 'assistant',
    label: '智能助手',
    routes: ['/chatbot', '/data', '/audit', '/code', '/translate', '/security', '/hubs/data'],
    mega: {
      columns: [
        {
          label: '对话与数据',
          items: [
            {
              title: '数据工作台',
              desc: '问数/报表/数据源/SQL聚合',
              icon: DataAnalysis,
              to: '/hubs/data'
            },
            {
              title: '智能客服',
              desc: '7×24 自动应答',
              icon: ChatDotRound,
              to: '/chatbot/chat',
              permission: 'chatbot:use'
            },
            {
              title: '数据分析',
              desc: '自然语言取数',
              icon: DataAnalysis,
              to: '/data/query',
              permission: 'data:use'
            },
            {
              title: 'SQL 工具',
              desc: 'SQL 优化与安全审计',
              icon: DataAnalysis,
              to: '/data/sql-tool',
              permission: 'data:use'
            },
            {
              title: '数据库设计',
              desc: '从需求生成表结构',
              icon: DataAnalysis,
              to: '/data/db-design'
            },
            {
              title: '智能报表',
              desc: '保存的报表与图表',
              icon: TrendCharts,
              to: '/data/report',
              permission: 'data:use'
            },
            {
              title: '数据源管理',
              desc: '连接数据库与测试',
              icon: Connection,
              to: '/data/source',
              permission: 'data:use'
            },
            { title: '内容审核', desc: '文本 / 图像合规', icon: SetUp, to: '/audit/text' },
            { title: '图像审核', desc: '图片违规检测', icon: Picture, to: '/audit/image' },
            { title: '我的申诉', desc: '审核结果申诉', icon: Tickets, to: '/audit/appeals' }
          ]
        },
        {
          label: '代码工具',
          items: [
            { title: '代码生成', desc: '需求即代码', icon: Cpu, to: '/code/generator' },
            { title: '代码审查', desc: '智能 Code Review', icon: View, to: '/code/reviewer' },
            { title: '安全审计', desc: '检测代码安全漏洞', icon: Lock, to: '/security/audit' }
          ]
        },
        {
          label: '翻译服务',
          items: [
            {
              title: '文本翻译',
              desc: '多语种即时互译',
              icon: RefreshRight,
              to: '/translate/text'
            },
            {
              title: '文档翻译',
              desc: '整篇文档保留排版',
              icon: Document,
              to: '/translate/document'
            }
          ]
        }
      ],
      feature: {
        tag: '新功能推荐',
        title: '客服知识库管理升级',
        desc: '新增文档分块与向量检索，问答准确率提升约 30%。',
        to: '/chatbot/kb',
        permission: 'chatbot:use'
      }
    }
  },
  {
    key: 'operation',
    label: '内容运营',
    routes: [
      '/accounts',
      '/content/calendar',
      '/content/metrics',
      '/brands',
      '/billing',
      '/drafts',
      '/publish',
      '/assets',
      '/hubs/compliance',
      '/hubs/tasks'
    ],
    mega: {
      columns: [
        {
          label: '运营工具',
          items: [
            {
              title: '发布中心',
              desc: '发布记录·日历·失败重试',
              icon: Calendar,
              to: '/publish',
              permission: 'aitoearn:use'
            },
            {
              title: '资产中心',
              desc: '生成产物统一归档复用',
              icon: CollectionTag,
              to: '/assets'
            },
            {
              title: '合规中心',
              desc: '审核与申诉一条链路',
              icon: SetUp,
              to: '/hubs/compliance'
            },
            {
              title: '任务中心',
              desc: '任务·草稿·重跑·导出',
              icon: List,
              to: '/hubs/tasks'
            },
            {
              title: '平台账号',
              desc: '多平台授权管理',
              icon: Connection,
              to: '/accounts',
              permission: 'aitoearn:use'
            },
            {
              title: '内容日历',
              desc: '排期与发布规划',
              icon: Calendar,
              to: '/content/calendar',
              permission: 'aitoearn:use'
            },
            {
              title: '内容效果',
              desc: '曝光/互动/转化看板',
              icon: TrendCharts,
              to: '/content/metrics',
              permission: 'aitoearn:use'
            },
            {
              title: '品牌资产',
              desc: '品牌档案与素材库',
              icon: CollectionTag,
              to: '/brands'
            },
            {
              title: '用量账单',
              desc: '积分消耗与成本导出',
              icon: Coin,
              to: '/billing'
            },
            {
              title: '草稿箱',
              desc: '草稿与待发布内容',
              icon: Document,
              to: '/drafts',
              permission: 'aitoearn:use'
            }
          ]
        }
      ],
      feature: {
        tag: '新功能推荐',
        title: '多平台账号一键授权管理',
        desc: '集中管理小红书、抖音、公众号等平台账号，授权后可直接发布内容。',
        to: '/accounts',
        permission: 'aitoearn:use'
      }
    }
  },
  {
    key: 'resource',
    label: '资源中心',
    routes: ['/market', '/showcases', '/help', '/tasks-market', '/hubs/resources'],
    mega: {
      columns: [
        {
          label: '应用与案例',
          items: [
            {
              title: '资源中心',
              desc: '模板·案例·市场聚合',
              icon: Goods,
              to: '/hubs/resources'
            },
            { title: '应用市场', desc: '探索更多能力', icon: Goods, to: '/market' },
            { title: '案例展示', desc: '精选优秀案例', icon: Trophy, to: '/showcases' },
            { title: '帮助中心', desc: '使用指南与文档', icon: QuestionFilled, to: '/help' },
            {
              title: '任务市场',
              desc: '发布与接取任务',
              icon: Goods,
              to: '/tasks-market',
              permission: 'aitoearn:use'
            },
            {
              title: '我发布的任务',
              desc: '查看接取与验收',
              icon: List,
              to: '/tasks-market/my',
              permission: 'aitoearn:use'
            },
            {
              title: '我接取的任务',
              desc: '提交内容与收益',
              icon: Tickets,
              to: '/tasks-market/accepted',
              permission: 'aitoearn:use'
            }
          ]
        }
      ],
      feature: {
        tag: '新功能推荐',
        title: '案例库已更新 120+ 优秀案例',
        desc: '覆盖小红书、抖音、公众号等主流平台，支持按行业与风格筛选。',
        to: '/showcases'
      }
    }
  },
  {
    key: 'mine',
    label: '我的',
    routes: [
      '/history',
      '/credits',
      '/profile',
      '/membership',
      '/billing/subscription',
      '/notifications',
      '/workspace/members',
      '/hubs/account',
      '/hubs/team'
    ],
    mega: {
      columns: [
        {
          label: '账户中心',
          items: [
            {
              title: '账户中心',
              desc: '充值·订单·订阅聚合',
              icon: Coin,
              to: '/hubs/account'
            },
            {
              title: '团队中心',
              desc: '空间·邀请·角色·共享',
              icon: User,
              to: '/hubs/team'
            },
            { title: '任务历史', desc: '查看历史任务', icon: List, to: '/history' },
            { title: '积分中心', desc: '余额与明细', icon: Coin, to: '/credits' },
            { title: '订单中心', desc: '订单与支付', icon: Tickets, to: '/membership/orders' },
            {
              title: '订阅与发票',
              desc: '空间订阅与开票',
              icon: Document,
              to: '/billing/subscription'
            },
            { title: '消息中心', desc: '系统通知', icon: Bell, to: '/notifications' },
            { title: '工作空间成员', desc: '成员与席位', icon: User, to: '/workspace/members' },
            { title: '个人中心', desc: '资料与设置', icon: User, to: '/profile' }
          ]
        }
      ],
      feature: {
        tag: '新功能推荐',
        title: '新用户注册即送 500 积分',
        desc: '完成首次生成再赠 200 积分，限时两周，名额有限先到先得。',
        to: '/credits'
      }
    }
  }
]

/* ---------- 菜单权限过滤 ---------- */
// 构建 to -> permission 映射，用于灰显与点击拦截
const permissionByTo = {}
menus.forEach((m) => {
  if (m.mega) {
    m.mega.columns.forEach((c) => {
      c.items.forEach((i) => {
        if (i.permission) permissionByTo[i.to] = i.permission
      })
    })
    if (m.mega.feature && m.mega.feature.permission) {
      permissionByTo[m.mega.feature.to] = m.mega.feature.permission
    }
  }
})

// 已登录用户无对应权限码时返回 true（用于灰显）
// 保守策略：未登录不灰显（触发 AuthModal）；userInfo 未加载或 permissions 为空不灰显
const itemDisabledByTo = (to) => {
  if (!authStore.isLoggedIn) return false
  const perm = permissionByTo[to]
  if (!perm) return false
  const perms = authStore.allPermissions
  if (!Array.isArray(perms) || perms.length === 0) return false
  return Array.isArray(perm) ? !perm.some((p) => perms.includes(p)) : !perms.includes(perm)
}

// 移动端抽屉与桌面端共用同一套权限与升级引导
const onMobileItemClick = (event, to) => {
  if (!authStore.isLoggedIn) {
    event.preventDefault()
    goPage(to)
    return
  }
  if (itemDisabledByTo(to)) {
    event.preventDefault()
    goPage(to)
  }
}

/* ---------- Mega Menu hover 控制 ---------- */
const openKey = ref(null)
const openMenu = (menu) => {
  openKey.value = menu && menu.mega ? menu.key : null
}
const closeMenu = () => {
  openKey.value = null
}
const goPage = (to) => {
  if (!authStore.isLoggedIn) {
    authStore.openAuthModal('login', to)
    closeMenu()
    return
  }
  if (itemDisabledByTo(to)) {
    closeMenu()
    ElMessageBox.confirm('该功能需要更高等级会员，是否前往升级？', '权限提示', {
      confirmButtonText: '去升级',
      cancelButtonText: '暂不',
      type: 'warning'
    })
      .then(() => router.push('/membership/upgrade'))
      .catch(() => {})
    return
  }
  closeMenu()
  router.push(to)
}

/* ---------- 当前激活菜单 ---------- */
const activeKey = computed(() => {
  const p = route.path
  for (const m of menus) {
    if (
      m.routes.some((r) => p === r || p.startsWith(r + '/') || (r !== '/home' && p.startsWith(r)))
    ) {
      return m.key
    }
  }
  return 'home'
})

const isMenuActive = (menu) => activeKey.value === menu.key

/* ---------- 退出登录 ---------- */
const handleLogout = () => {
  ElMessageBox.confirm('确定要退出登录吗？', '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning'
  })
    .then(() => {
      authStore.logout()
      ElMessage.success('已退出登录')
      router.push('/home')
    })
    .catch(() => {})
}
</script>

<template>
  <div class="layout">
    <QuickSidebar />
    <InfoSidebar />

    <header class="header" @mouseleave="closeMenu">
      <div class="header-inner">
        <!-- 左侧：Logo + 主菜单 -->
        <div class="header-left">
          <router-link to="/home" class="logo" @mouseenter="closeMenu">
            <span class="logo-mark">M</span>
            <span class="logo-text">MarketGen AI</span>
          </router-link>

          <button v-if="isMobile" class="mobile-menu-btn" @click="mobileMenuVisible = true">
            <el-icon><Menu /></el-icon>
          </button>

          <nav class="nav">
            <div
              v-for="menu in menus"
              :key="menu.key"
              class="menu-group"
              @mouseenter="openMenu(menu)"
            >
              <router-link
                v-if="menu.to"
                :to="menu.to"
                class="nav-item"
                :class="{ active: isMenuActive(menu) }"
              >
                {{ menu.label }}
              </router-link>
              <span
                v-else
                class="nav-item nav-item--trigger"
                :class="{ active: isMenuActive(menu), 'is-open': openKey === menu.key }"
              >
                {{ menu.label }}
                <el-icon class="nav-caret"><ArrowDown /></el-icon>
              </span>
            </div>
          </nav>
        </div>

        <!-- 右侧：搜索 + 积分 + 用户 -->
        <div class="header-right">
          <div class="search-trigger" @click="router.push('/search')">
            <el-icon class="search-icon"><Search /></el-icon>
            <span class="search-text">搜索功能...</span>
            <span class="search-kbd">⌘K</span>
          </div>

          <router-link
            v-if="authStore.isLoggedIn"
            to="/credits"
            class="points-display"
            @mouseenter="closeMenu"
          >
            <svg
              class="points-gem"
              viewBox="0 0 24 24"
              width="14"
              height="14"
              fill="currentColor"
              aria-hidden="true"
            >
              <path d="M12 2 2 9l10 13L22 9 12 2z" />
            </svg>
            <span class="points-value">{{ points ?? '--' }}</span>
          </router-link>

          <el-popover
            v-if="authStore.isLoggedIn"
            v-model:visible="notifyPopoverVisible"
            placement="bottom-end"
            :width="320"
            trigger="click"
            @show="onNotifyPopoverShow"
          >
            <template #reference>
              <span class="bell-wrap">
                <el-badge :value="unreadCount" :hidden="unreadCount === 0" :max="99" class="bell-badge">
                  <el-icon class="bell-icon"><Bell /></el-icon>
                </el-badge>
              </span>
            </template>
            <div class="notify-pop">
              <div class="notify-pop-title">
                <span>通知</span>
                <router-link to="/notifications" class="notify-pop-all" @click="closeNotifyPopover"
                  >查看全部</router-link
                >
              </div>
              <div v-if="recentNotifications.length === 0" class="notify-pop-empty">暂无未读通知</div>
              <div
                v-for="n in recentNotifications"
                :key="n.id"
                class="notify-pop-item"
                @click="handleNotifyRead(n)"
              >
                <div class="notify-pop-item-title">{{ n.title }}</div>
                <div class="notify-pop-item-content">{{ n.content }}</div>
              </div>
            </div>
          </el-popover>

          <el-button
            v-if="!authStore.isLoggedIn"
            type="primary"
            class="login-entry-btn"
            @click="authStore.openAuthModal('login')"
          >
            登录 / 注册
          </el-button>

          <el-tooltip
            v-else
            :content="authStore.nickname || '用户'"
            placement="bottom"
            :show-after="200"
          >
            <el-dropdown
              trigger="click"
              :teleported="true"
              @command="(c) => (c === 'logout' ? handleLogout() : router.push(c))"
            >
              <span class="avatar-wrap">
                <span class="avatar">{{ (authStore.nickname || '用户').charAt(0) }}</span>
                <span class="user-name">{{ authStore.nickname || '用户' }}</span>
                <el-tag :type="levelTagType" size="small" class="level-badge" effect="light">{{
                  levelText
                }}</el-tag>
                <span v-if="canUpgrade" class="upgrade-entry" @click.stop="goUpgrade"
                  >升级会员</span
                >
              </span>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="/notifications">消息中心</el-dropdown-item>
                  <el-dropdown-item command="/profile">个人中心</el-dropdown-item>
                  <el-dropdown-item command="/credits">积分中心</el-dropdown-item>
                  <el-dropdown-item command="/membership/orders">订单中心</el-dropdown-item>
                  <el-dropdown-item command="/history" divided>任务历史</el-dropdown-item>
                  <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </el-tooltip>
        </div>
      </div>

      <!-- Mega Menu 全宽面板 -->
      <transition name="mega-slide">
        <div v-if="openKey" class="mega-panel">
          <div class="mega-inner">
            <div
              v-for="menu in menus.filter((m) => m.key === openKey)"
              :key="menu.key"
              class="mega-grid"
              :class="`mega-grid--cols-${menu.mega.columns.length + (menu.mega.feature ? 1 : 0)}`"
            >
              <div v-for="(col, ci) in menu.mega.columns" :key="ci" class="mega-col">
                <div class="mega-col-label">{{ col.label }}</div>
                <div class="mega-col-line"></div>
                <div class="mega-items">
                  <div
                    v-for="item in col.items"
                    :key="item.title"
                    class="mega-item"
                    @click="goPage(item.to)"
                  >
                    <div class="mega-item-icon">
                      <el-icon><component :is="item.icon" /></el-icon>
                    </div>
                    <div class="mega-item-body">
                      <div class="mega-item-title">{{ item.title }}</div>
                      <div class="mega-item-desc">{{ item.desc }}</div>
                    </div>
                  </div>
                </div>
              </div>

              <!-- 最后一列：深色新功能推荐卡片（未配置时不展示） -->
              <div v-if="menu.mega.feature" class="mega-col mega-col--feature">
                <div
                  class="feature-card"
                  :class="{ 'menu-disabled': itemDisabledByTo(menu.mega.feature.to) }"
                  @click="goPage(menu.mega.feature.to)"
                >
                  <div class="feature-tag">{{ menu.mega.feature.tag }}</div>
                  <div class="feature-title">{{ menu.mega.feature.title }}</div>
                  <div class="feature-desc">{{ menu.mega.feature.desc }}</div>
                  <div class="feature-cta">立即查看 →</div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </transition>
    </header>

    <TemplatePrefillBar />

    <el-drawer
      v-model="mobileMenuVisible"
      direction="ltr"
      size="80%"
      :with-header="false"
      class="mobile-nav-drawer"
    >
      <div class="mobile-nav-content">
        <div class="mobile-nav-header">
          <span class="mobile-nav-title">导航菜单</span>
          <el-icon class="mobile-nav-close" @click="mobileMenuVisible = false"><Close /></el-icon>
        </div>
        <nav class="mobile-nav">
          <router-link
            to="/search"
            class="mobile-search-entry"
            @click="mobileMenuVisible = false"
          >
            <el-icon><Search /></el-icon>
            <span>搜索功能、模板与内容</span>
          </router-link>
          <div v-for="menu in menus" :key="menu.key" class="mobile-menu-group">
            <div class="mobile-menu-label" @click="toggleMobileGroup(menu.key)">
              <router-link v-if="menu.to" :to="menu.to" @click="mobileMenuVisible = false">{{
                menu.label
              }}</router-link>
              <span v-else>{{ menu.label }}</span>
              <el-icon v-if="menu.mega" class="mobile-caret"><ArrowDown /></el-icon>
            </div>
            <div v-if="menu.mega && expandedMobileGroups[menu.key]" class="mobile-submenu">
              <div v-for="col in menu.mega.columns" :key="col.label" class="mobile-submenu-col">
                <div class="mobile-submenu-title">{{ col.label }}</div>
                <div
                  v-for="item in col.items"
                  :key="item.to"
                  class="mobile-submenu-item"
                  @click="mobileMenuVisible = false"
                >
                  <router-link :to="item.to" @click="onMobileItemClick($event, item.to)">
                    <el-icon><component :is="item.icon" /></el-icon>
                    <div>
                      <div class="item-title">{{ item.title }}</div>
                      <div class="item-desc">{{ item.desc }}</div>
                    </div>
                  </router-link>
                </div>
              </div>
            </div>
          </div>
        </nav>
        <div class="mobile-nav-footer">
          <router-link
            v-if="!authStore.isLoggedIn"
            to="#"
            class="mobile-login-btn"
            @click="openLogin"
            >登录 / 注册</router-link
          >
        </div>
      </div>
    </el-drawer>

    <main class="main">
      <router-view v-slot="{ Component, route }">
        <transition name="fade-slide" mode="out-in">
          <component :is="Component" :key="route.fullPath" />
        </transition>
      </router-view>
    </main>

    <AuthModal />

    <footer class="footer">
      <div class="footer-inner">
        <span class="footer-text">蜀ICP备2026040190号</span>
      </div>
    </footer>
  </div>
</template>

<style scoped>
.layout {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

.header {
  position: sticky;
  top: 0;
  z-index: 100;
  background: rgba(253, 252, 248, 0.82);
  backdrop-filter: saturate(180%) blur(18px);
  -webkit-backdrop-filter: saturate(180%) blur(18px);
  border-bottom: 1px solid var(--ds-border);
}

.header-inner {
  max-width: 1440px;
  margin: 0 auto;
  height: 68px;
  padding: 0 28px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 44px;
}

/* ---------- Logo ---------- */
.logo {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
  white-space: nowrap;
}

.logo-mark {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: #1a1814;
  color: var(--ds-primary);
  font-family: var(--ds-font-display);
  font-size: 19px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  letter-spacing: -0.02em;
}

.logo-text {
  font-family: var(--ds-font-display);
  font-size: 19px;
  font-weight: 700;
  color: var(--ds-text);
  letter-spacing: -0.015em;
}

/* ---------- 主菜单 ---------- */
.nav {
  display: flex;
  gap: 6px;
  height: 68px;
  align-items: center;
}

.menu-group {
  position: static;
  height: 100%;
  display: flex;
  align-items: center;
}

.nav-item {
  position: relative;
  padding: 10px 14px;
  font-family: var(--ds-font-display);
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text-secondary);
  transition: var(--ds-transition);
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 100%;
  white-space: nowrap;
}

.nav-item:hover {
  color: var(--ds-text);
}

.nav-item.active {
  color: var(--ds-text);
}

.nav-item.active::after {
  content: '';
  position: absolute;
  left: 14px;
  right: 14px;
  bottom: 14px;
  height: 2px;
  background: var(--ds-primary);
  border-radius: 2px;
}

.nav-item--trigger.is-open {
  color: var(--ds-text);
}

.nav-caret {
  font-size: 11px;
  transition: transform 0.22s ease;
}

.nav-item--trigger.is-open .nav-caret {
  transform: rotate(180deg);
}

/* ---------- 右侧区 ---------- */
.header-right {
  display: flex;
  align-items: center;
  gap: 18px;
}

.search-trigger {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 12px;
  border: 1px solid var(--ds-border);
  border-radius: 8px;
  background: var(--ds-bg);
  cursor: pointer;
  transition: var(--ds-transition);
  min-width: 168px;
}

.search-trigger:hover {
  border-color: var(--ds-border-strong);
  background: var(--ds-bg-elevated);
}

.search-icon {
  font-size: 14px;
  color: var(--ds-text-tertiary);
}

.search-text {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  flex: 1;
}

.search-kbd {
  font-family: var(--ds-font-mono);
  font-size: 11px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
  background: var(--ds-bg-page);
  padding: 1px 6px;
  border-radius: 4px;
  border: 1px solid var(--ds-border);
}

/* ---------- 积分显示 ---------- */
.points-display {
  display: flex;
  align-items: baseline;
  gap: 6px;
  padding: 6px 14px;
  border-radius: 8px;
  background: rgba(212, 168, 87, 0.1);
  border: 1px solid rgba(212, 168, 87, 0.22);
  transition: var(--ds-transition);
  white-space: nowrap;
  flex-shrink: 0;
}

/* ---------- 登录入口按钮（未登录态） ---------- */
.login-entry-btn {
  height: 36px;
  padding: 0 18px !important;
  font-size: 13px;
  font-weight: 600;
  border-radius: 8px !important;
  flex-shrink: 0;
  white-space: nowrap;
}

.points-display:hover {
  background: rgba(212, 168, 87, 0.16);
  border-color: rgba(212, 168, 87, 0.4);
}

.points-gem {
  color: var(--ds-primary-dark);
  flex-shrink: 0;
}

.points-value {
  font-family: var(--ds-font-display);
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-primary-dark);
  letter-spacing: -0.01em;
}

/* ---------- 用户头像 ---------- */
.avatar-wrap {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  outline: none;
  flex-shrink: 0;
  white-space: nowrap;
}

.avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: #1a1814;
  color: var(--ds-primary);
  font-family: var(--ds-font-display);
  font-size: 14px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}

.user-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-text);
  max-width: 90px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.level-badge {
  margin-left: 2px;
  border-radius: 6px !important;
  font-weight: 600;
  flex-shrink: 0;
}

.upgrade-entry {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-primary);
  cursor: pointer;
  transition: var(--ds-transition);
  white-space: nowrap;
  flex-shrink: 0;
  padding: 2px 8px;
  border-radius: 6px;
  background: rgba(212, 168, 87, 0.1);
}

.upgrade-entry:hover {
  background: rgba(212, 168, 87, 0.2);
  color: var(--ds-primary-dark);
}

/* ---------- Mega Menu 面板 ---------- */
.mega-panel {
  position: absolute;
  top: 100%;
  left: 0;
  right: 0;
  z-index: 101;
  background: var(--ds-bg-elevated);
  border-top: 1px solid var(--ds-border);
  border-bottom: 1px solid var(--ds-border);
  box-shadow: var(--ds-shadow-float);
  max-height: calc(100vh - 64px);
  overflow-y: auto;
}

.mega-inner {
  max-width: 1240px;
  margin: 0 auto;
  padding: 28px 28px 32px;
}

.mega-grid {
  display: grid;
  gap: 28px;
  align-items: start;
}

.mega-grid--cols-2 {
  grid-template-columns: 1fr 1fr;
}

.mega-grid--cols-3 {
  grid-template-columns: 1fr 1fr 1fr;
}

.mega-grid--cols-4 {
  grid-template-columns: 1fr 1fr 1fr 1.1fr;
}

.mega-grid--cols-5 {
  grid-template-columns: 1fr 1fr 1fr 1fr 1.1fr;
}

.mega-col {
  min-width: 0;
}

.mega-col-label {
  font-family: var(--ds-font-mono);
  font-size: 11px;
  font-weight: 600;
  text-transform: uppercase;
  color: var(--ds-text-tertiary);
  letter-spacing: 0.1em;
  margin-bottom: 10px;
}

.mega-col-line {
  height: 1px;
  background: var(--ds-border);
  margin-bottom: 14px;
}

.mega-items {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.mega-item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 10px 12px;
  border-radius: 10px;
  cursor: pointer;
  transition: var(--ds-transition);
}

.mega-item:hover {
  background: var(--ds-bg-page);
}

.mega-item-icon {
  flex-shrink: 0;
  width: 36px;
  height: 36px;
  border-radius: 9px;
  background: rgba(212, 168, 87, 0.12);
  color: var(--ds-primary-dark);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 17px;
  transition: var(--ds-transition);
}

.mega-item:hover .mega-item-icon {
  background: var(--ds-primary);
  color: #fff;
}

.mega-item-body {
  min-width: 0;
  padding-top: 1px;
}

.mega-item-title {
  font-family: var(--ds-font-display);
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 2px;
}

.mega-item-desc {
  font-size: 12px;
  color: var(--ds-text-tertiary);
  line-height: 1.5;
}

/* ---------- 无权限菜单灰显 ---------- */
.mega-item.menu-disabled,
.feature-card.menu-disabled {
  opacity: 0.45;
  cursor: not-allowed;
  pointer-events: auto;
}

.mega-item.menu-disabled:hover {
  background: transparent;
}

.mega-item.menu-disabled:hover .mega-item-icon {
  background: rgba(212, 168, 87, 0.12);
  color: var(--ds-text-tertiary);
}

/* ---------- 深色新功能推荐卡片 ---------- */
.mega-col--feature {
  display: flex;
}

.feature-card {
  width: 100%;
  background: #1a1814;
  border-radius: 14px;
  padding: 20px 22px;
  cursor: pointer;
  transition: var(--ds-transition);
  display: flex;
  flex-direction: column;
  position: relative;
  overflow: hidden;
}

.feature-card::before {
  content: '';
  position: absolute;
  top: -30px;
  right: -30px;
  width: 120px;
  height: 120px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(212, 168, 87, 0.28), transparent 70%);
  pointer-events: none;
}

.feature-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 16px 40px -16px rgba(26, 24, 20, 0.5);
}

.feature-tag {
  font-family: var(--ds-font-mono);
  font-size: 10px;
  font-weight: 600;
  text-transform: uppercase;
  color: var(--ds-primary);
  letter-spacing: 0.1em;
  margin-bottom: 10px;
  position: relative;
}

.feature-title {
  font-family: var(--ds-font-display);
  font-size: 17px;
  font-weight: 700;
  color: #fdfcf8;
  line-height: 1.3;
  margin-bottom: 8px;
  position: relative;
}

.feature-desc {
  font-size: 12px;
  color: rgba(253, 252, 248, 0.7);
  line-height: 1.6;
  flex: 1;
  position: relative;
}

.feature-cta {
  font-family: var(--ds-font-display);
  font-size: 13px;
  font-weight: 600;
  color: var(--ds-primary);
  margin-top: 14px;
  position: relative;
}

/* ---------- Mega 下滑动画 ---------- */
.mega-slide-enter-active {
  transition:
    opacity 0.22s ease,
    transform 0.28s cubic-bezier(0.22, 0.61, 0.36, 1);
}

.mega-slide-leave-active {
  transition:
    opacity 0.18s ease,
    transform 0.2s cubic-bezier(0.22, 0.61, 0.36, 1);
}

.mega-slide-enter-from {
  opacity: 0;
  transform: translateY(-12px);
}

.mega-slide-leave-to {
  opacity: 0;
  transform: translateY(-8px);
}

/* ---------- 主内容区 ---------- */
.main {
  flex: 1;
  width: 100%;
}

/* 宽屏为右侧信息栏预留空间，避免页面内容被悬浮栏遮挡 */
@media (min-width: 1401px) {
  .main {
    padding-right: 320px;
  }
}

.fade-slide-enter-active,
.fade-slide-leave-active {
  transition:
    opacity 0.3s ease,
    transform 0.3s cubic-bezier(0.22, 0.61, 0.36, 1);
}

.fade-slide-enter-from {
  opacity: 0;
  transform: translateY(12px);
}

.fade-slide-leave-to {
  opacity: 0;
  transform: translateY(-10px);
}

/* ---------- 响应式 ---------- */
@media (max-width: 960px) {
  .user-name {
    display: none;
  }
  .level-badge,
  .upgrade-entry {
    display: none;
  }
  .search-text {
    display: none;
  }
  .search-trigger {
    min-width: auto;
    padding: 7px 10px;
  }
  .header-left {
    gap: 20px;
  }
  .nav {
    gap: 2px;
  }
  .nav-item {
    padding: 10px 8px;
    font-size: 14px;
  }
}

@media (max-width: 720px) {
  .points-display {
    padding: 6px 10px;
  }
  .points-label {
    display: none;
  }
  .logo-text {
    display: none;
  }
}

/* ---------- 移动端 H5 适配 ---------- */
.mobile-menu-btn {
  display: none;
  background: transparent;
  border: none;
  cursor: pointer;
  padding: 8px;
  font-size: 20px;
  color: var(--ds-text);
}

@media (max-width: 768px) {
  .mobile-menu-btn {
    display: flex;
    align-items: center;
  }
  .nav {
    display: none !important;
  }
  .header-inner {
    padding: 0 16px;
    height: 56px;
  }
  .header-right {
    gap: 8px;
  }
  .search-trigger {
    display: none;
  }
  /* 移动端保留积分入口，避免只能经「我的 → 积分中心」两步进入 */
  .points-display {
    display: inline-flex;
    padding: 5px 9px;
    gap: 4px;
  }
  .points-value {
    font-size: 14px;
  }
  .login-entry-btn {
    padding: 6px 12px;
    font-size: 13px;
  }
  .user-name {
    display: none;
  }
  .level-badge,
  .upgrade-entry {
    display: none;
  }
}
.bell-wrap {
  display: inline-flex;
  align-items: center;
  cursor: pointer;
  padding: 0 10px;
  color: #5c5648;
}
.bell-icon {
  font-size: 18px;
}
.bell-badge :deep(.el-badge__content) {
  font-size: 10px;
}
.notify-pop-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 600;
  color: #1a1814;
  margin-bottom: 8px;
}
.notify-pop-all {
  font-size: 12px;
  color: #4d6bfe;
  text-decoration: none;
}
.notify-pop-empty {
  text-align: center;
  color: #909399;
  font-size: 12px;
  padding: 18px 0;
}
.notify-pop-item {
  padding: 8px 4px;
  border-bottom: 1px solid #f2f2f2;
  cursor: pointer;
}
.notify-pop-item:last-child {
  border-bottom: none;
}
.notify-pop-item-title {
  font-size: 13px;
  font-weight: 600;
  color: #1a1814;
}
.notify-pop-item-content {
  font-size: 12px;
  color: #909399;
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>

<style>
/* 移动端抽屉内容样式（el-drawer 默认 teleport 到 body，需用非 scoped 样式穿透） */
.mobile-nav-content {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.mobile-nav-drawer .el-drawer__body {
  padding: 0;
  display: flex;
  flex-direction: column;
}

.mobile-nav-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid var(--ds-border-light, rgba(0, 0, 0, 0.06));
}

.mobile-nav-title {
  font-family: var(--ds-font-display, 'Fraunces', serif);
  font-size: 18px;
  font-weight: 600;
  color: var(--ds-text);
}

.mobile-nav-close {
  font-size: 20px;
  cursor: pointer;
  color: var(--ds-text-tertiary, #999);
}

.mobile-nav {
  flex: 1;
  overflow-y: auto;
  padding: 8px 0;
}

/* 移动端全局搜索入口 */
.mobile-search-entry {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 4px 16px 12px;
  padding: 10px 14px;
  border-radius: 10px;
  background: #f5f7ff;
  color: var(--ds-text-secondary, #606266);
  font-size: 14px;
  text-decoration: none;
}

.mobile-search-entry:hover {
  background: #edf1ff;
}

.mobile-menu-group {
  border-bottom: 1px solid var(--ds-border-light, rgba(0, 0, 0, 0.06));
}

.mobile-menu-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 20px;
  cursor: pointer;
  font-size: 15px;
  font-weight: 500;
  color: var(--ds-text);
}

.mobile-menu-label a {
  color: inherit;
  text-decoration: none;
  flex: 1;
}

.mobile-caret {
  font-size: 14px;
  color: var(--ds-text-tertiary, #999);
  transition: transform 0.2s;
}

.mobile-submenu {
  padding: 0 20px 12px;
  background: var(--ds-bg-elevated, #faf8f5);
}

.mobile-submenu-col {
  padding: 8px 0;
}

.mobile-submenu-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--ds-text-tertiary, #999);
  text-transform: uppercase;
  letter-spacing: 0.05em;
  margin-bottom: 4px;
}

.mobile-submenu-item a {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 8px;
  color: var(--ds-text);
  text-decoration: none;
  border-radius: 6px;
}

.mobile-submenu-item a:hover {
  background: var(--ds-bg, #fff);
}

.mobile-submenu-item .el-icon {
  font-size: 18px;
  color: var(--ds-primary, #d4a857);
}

.mobile-submenu-item .item-title {
  font-size: 14px;
  font-weight: 500;
}

.mobile-submenu-item .item-desc {
  font-size: 12px;
  color: var(--ds-text-tertiary, #999);
}

.mobile-nav-footer {
  padding: 16px 20px;
  border-top: 1px solid var(--ds-border-light, rgba(0, 0, 0, 0.06));
}

.mobile-login-btn {
  display: block;
  text-align: center;
  padding: 12px;
  background: var(--ds-primary, #d4a857);
  color: #fff;
  border-radius: 8px;
  text-decoration: none;
  font-weight: 600;
}

.footer {
  flex-shrink: 0;
  background: var(--ds-bg-page, #faf8f5);
  border-top: 1px solid var(--ds-border, rgba(0, 0, 0, 0.08));
  padding: 16px 0;
  text-align: center;
}

.footer-inner {
  max-width: 1240px;
  margin: 0 auto;
  padding: 0 28px;
}

.footer-text {
  font-size: 12px;
  color: var(--ds-text-tertiary, #999);
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
}
</style>
