import { createRouter, createWebHistory } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../store/auth'
import { resolveFeaturePermission } from '../composables/useFeaturePermission'
import { track } from '../utils/track'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('../views/Login.vue'),
    meta: { public: true }
  },
  {
    path: '/forgot-password',
    name: 'ForgotPassword',
    component: () => import('../views/ForgotPassword.vue'),
    meta: { public: true }
  },
  {
    path: '/',
    component: () => import('../layout/UserLayout.vue'),
    redirect: '/home',
    children: [
      {
        path: 'home',
        name: 'Home',
        component: () => import('../views/Home.vue'),
        meta: { title: '工作台' }
      },
      {
        path: 'notifications',
        name: 'Notifications',
        component: () => import('../views/Notifications.vue'),
        meta: { title: '消息中心' }
      },
      {
        path: 'generate',
        name: 'Generate',
        component: () => import('../views/Generate.vue'),
        meta: { title: '内容生成' }
      },
      {
        path: 'generate/stream',
        name: 'StreamGenerate',
        component: () => import('../views/generate/StreamGenerate.vue'),
        meta: { title: '文案生成' }
      },
      {
        path: 'xhs/studio',
        name: 'XhsStudio',
        component: () => import('../views/xhs/XhsStudio.vue'),
        meta: { title: '小红书工作台' }
      },
      {
        path: 'wechat/studio',
        name: 'WechatArticleStudio',
        component: () => import('../views/wechat/WechatArticleStudio.vue'),
        meta: { title: '公众号工作台' }
      },
      {
        path: 'workspace/members',
        name: 'WorkspaceMembers',
        component: () => import('../views/workspace/Members.vue'),
        meta: { title: '工作空间成员' }
      },
      {
        path: 'billing/subscription',
        name: 'Subscription',
        component: () => import('../views/billing/Subscription.vue'),
        meta: { title: '订阅与发票' }
      },
      {
        path: 'ai-image',
        name: 'AiImage',
        component: () => import('../views/ai/AiImage.vue'),
        meta: { title: 'AI配图' }
      },
      {
        path: 'history',
        name: 'History',
        component: () => import('../views/History.vue'),
        meta: { title: '任务历史' }
      },
      {
        path: 'showcases',
        name: 'Showcases',
        component: () => import('../views/Showcases.vue'),
        meta: { title: '案例展示' }
      },
      {
        path: 'video-script',
        name: 'VideoScript',
        component: () => import('../views/VideoScript.vue'),
        meta: { title: '视频脚本' }
      },
      {
        path: 'profile',
        name: 'Profile',
        component: () => import('../views/Profile.vue'),
        meta: { title: '个人中心' }
      },
      {
        path: 'chatbot/chat',
        name: 'ChatbotChat',
        component: () => import('../views/chatbot/ChatCenter.vue'),
        meta: { title: '智能客服' }
      },
      {
        path: 'chatbot/kb',
        name: 'ChatbotKb',
        component: () => import('../views/chatbot/KbManage.vue'),
        meta: { title: '知识库' }
      },
      {
        path: 'chatbot/config',
        name: 'ChatbotConfig',
        component: () => import('../views/chatbot/ChatConfig.vue'),
        meta: { title: '客服配置' }
      },
      {
        path: 'chatbot/history',
        redirect: '/chatbot/chat'
      },
      {
        path: 'data/query',
        name: 'DataQuery',
        component: () => import('../views/data/DataQuery.vue'),
        meta: { title: '数据分析' }
      },
      {
        path: 'data/report',
        name: 'DataReport',
        component: () => import('../views/data/DataReport.vue'),
        meta: { title: '智能报表' }
      },
      {
        path: 'data/source',
        name: 'DataSource',
        component: () => import('../views/data/DataSource.vue'),
        meta: { title: '数据源管理' }
      },
      {
        path: 'data/sql-tool',
        name: 'SqlTool',
        component: () => import('../views/data/SqlTool.vue'),
        meta: { title: 'SQL工具' }
      },
      {
        path: 'credits/center',
        name: 'CreditsCenter',
        component: () => import('../views/credits/CreditsCenter.vue'),
        meta: { title: '积分中心' }
      },
      {
        path: 'credits/recharge',
        name: 'CreditsRecharge',
        component: () => import('../views/credits/CreditsRecharge.vue'),
        meta: { title: '积分充值' }
      },
      {
        path: 'membership/upgrade',
        name: 'MembershipUpgrade',
        component: () => import('../views/membership/MembershipUpgrade.vue'),
        meta: { title: '会员升级' }
      },
      {
        path: 'membership/payment',
        name: 'MembershipPayment',
        component: () => import('../views/membership/Payment.vue'),
        meta: { title: '订单支付' }
      },
      {
        path: 'membership/orders',
        name: 'OrderCenter',
        component: () => import('../views/membership/OrderCenter.vue'),
        meta: { title: '订单中心' }
      },
      {
        path: 'audit/text',
        name: 'AuditText',
        component: () => import('../views/audit/TextAudit.vue'),
        meta: { title: '文本审核' }
      },
      {
        path: 'audit/image',
        name: 'AuditImage',
        component: () => import('../views/audit/ImageAudit.vue'),
        meta: { title: '图像审核' }
      },
      {
        path: 'audit/appeals',
        name: 'AuditAppeals',
        component: () => import('../views/audit/Appeals.vue'),
        meta: { title: '我的申诉' }
      },
      {
        path: 'voice/tts',
        name: 'VoiceTts',
        component: () => import('../views/voice/TTS.vue'),
        meta: {
          title: '语音合成'
        }
      },
      {
        path: 'voice/asr',
        name: 'VoiceAsr',
        component: () => import('../views/voice/ASR.vue'),
        meta: { title: '语音识别' }
      },
      {
        path: 'voice/realtime',
        name: 'VoiceRealtime',
        component: () => import('../views/voice/RealtimeVoice.vue'),
        meta: { title: '实时语音', feature: 'voice_asr' }
      },
      {
        path: 'credits',
        redirect: '/credits/center'
      },
      {
        path: 'office/document',
        name: 'OfficeDocument',
        component: () => import('../views/office/DocumentAssistant.vue'),
        meta: { title: '文档助手', feature: 'office_summarize' }
      },
      {
        path: 'office/meeting',
        name: 'OfficeMeeting',
        component: () => import('../views/office/MeetingNotes.vue'),
        meta: { title: '会议纪要', feature: 'office_meeting_summary' }
      },
      {
        path: 'office/ppt',
        name: 'OfficePpt',
        component: () => import('../views/office/PptGenerator.vue'),
        meta: { title: 'PPT生成', feature: 'office_ppt' }
      },
      {
        path: 'code/generator',
        name: 'CodeGenerator',
        component: () => import('../views/code/CodeGenerator.vue'),
        meta: { title: '代码生成', feature: 'code_generate' }
      },
      {
        path: 'code/reviewer',
        name: 'CodeReviewer',
        component: () => import('../views/code/CodeReviewer.vue'),
        meta: { title: '代码审查', feature: 'code_review' }
      },
      {
        path: 'translate/text',
        name: 'TextTranslate',
        component: () => import('../views/translate/TextTranslate.vue'),
        meta: { title: '文本翻译', feature: 'translate_text' }
      },
      {
        path: 'translate/document',
        name: 'DocumentTranslate',
        component: () => import('../views/translate/DocumentTranslate.vue'),
        meta: { title: '文档翻译', feature: 'translate_document' }
      },
      {
        path: 'ai-agent',
        name: 'AiAgent',
        component: () => import('../views/ai-agent/AgentChat.vue'),
        meta: { title: 'AI Agent' }
      },
      {
        path: 'accounts',
        name: 'PlatformAccounts',
        component: () => import('../views/accounts/AccountList.vue'),
        meta: { title: '平台账号' }
      },
      {
        path: 'prompts-gallery',
        name: 'PromptGallery',
        component: () => import('../views/prompts/PromptGallery.vue'),
        meta: { title: '提示词模板' }
      },
      {
        path: 'market',
        name: 'MarketPlace',
        component: () => import('../views/market/MarketPlace.vue'),
        meta: { title: '应用市场' }
      },
      {
        path: 'help',
        name: 'HelpCenter',
        component: () => import('../views/help/HelpCenter.vue'),
        meta: { title: '帮助中心' }
      },
      {
        path: 'search',
        name: 'GlobalSearch',
        component: () => import('../views/help/GlobalSearch.vue'),
        meta: { title: '全局搜索' }
      },
      {
        path: 'tasks-market',
        name: 'TaskMarketList',
        component: () => import('../views/tasks-market/TaskList.vue'),
        meta: { title: '任务市场' }
      },
      {
        path: 'tasks-market/create',
        name: 'TaskMarketCreate',
        component: () => import('../views/tasks-market/CreateTask.vue'),
        meta: { title: '创建任务' }
      },
      {
        path: 'tasks-market/my',
        name: 'TaskMarketMy',
        component: () => import('../views/tasks-market/MyTasks.vue'),
        meta: { title: '我发布的任务' }
      },
      {
        path: 'tasks-market/accepted',
        name: 'TaskMarketAccepted',
        component: () => import('../views/tasks-market/AcceptedTasks.vue'),
        meta: { title: '我接取的任务' }
      },
      {
        path: 'drafts',
        name: 'DraftList',
        component: () => import('../views/drafts/DraftList.vue'),
        meta: { title: '草稿箱' }
      },
      {
        path: 'content/calendar',
        name: 'ContentCalendar',
        component: () => import('../views/content/ContentCalendar.vue'),
        meta: { title: '内容日历' }
      },
      {
        path: 'content/metrics',
        name: 'ContentMetrics',
        component: () => import('../views/content/ContentMetrics.vue'),
        meta: { title: '内容效果' }
      },
      {
        path: 'brands',
        name: 'BrandManagement',
        component: () => import('../views/content/BrandManagement.vue'),
        meta: { title: '品牌资产' }
      },
      {
        path: 'billing',
        name: 'UsageBilling',
        component: () => import('../views/billing/UsageBilling.vue'),
        meta: { title: '用量账单' }
      },
      {
        path: 'ai-video',
        name: 'AiVideo',
        component: () => import('../views/ai/AiVideo.vue'),
        meta: { title: 'AI视频', feature: 'video_prompt_optimize' }
      },
      {
        path: 'video-agent',
        name: 'VideoAgent',
        component: () => import('../views/ai/VideoAgent.vue'),
        meta: { title: 'AI短视频工作室' }
      },
      {
        path: 'ad-agent',
        name: 'AdAgent',
        component: () => import('../views/ai/AdAgent.vue'),
        meta: { title: '广告Agent', feature: 'video_ad_agent' }
      },
      {
        path: 'document/generator',
        name: 'DocumentGenerator',
        component: () => import('../views/document/DocumentGenerator.vue'),
        meta: { title: '技术文档', feature: 'document_generate' }
      },
      {
        path: 'security/audit',
        name: 'SecurityAudit',
        component: () => import('../views/security/SecurityAudit.vue'),
        meta: { title: '安全审计' }
      },
      {
        path: 'canvas/animate',
        name: 'CanvasAnimation',
        component: () => import('../views/canvas/CanvasAnimation.vue'),
        meta: { title: 'Canvas动画' }
      },
      {
        path: 'product/prd',
        name: 'PrdGenerator',
        component: () => import('../views/product/PrdGenerator.vue'),
        meta: { title: 'PRD生成器', feature: 'prd_generate' }
      },
      {
        path: 'data/db-design',
        name: 'DbDesign',
        component: () => import('../views/data/DbDesign.vue'),
        meta: { title: '数据库设计' }
      },
      {
        path: 'ecommerce-product-set',
        name: 'EcommerceProductSet',
        component: () => import('../views/ai/EcommerceProductSet.vue'),
        meta: { title: '商品套图' }
      },
      {
        path: 'ecommerce-aplus',
        name: 'EcommerceAplus',
        component: () => import('../views/ai/EcommerceAplus.vue'),
        meta: { title: 'A+详情' }
      },
      {
        path: 'ecommerce-wearing',
        name: 'EcommerceWearing',
        component: () => import('../views/ai/EcommerceWearing.vue'),
        meta: { title: '服饰穿搭' }
      },
      {
        path: 'ecommerce-hit-replica',
        name: 'EcommerceHitReplica',
        component: () => import('../views/ai/EcommerceHitReplica.vue'),
        meta: { title: '爆款复刻' }
      },
      {
        path: 'ecommerce-detail-page',
        name: 'EcommerceDetailPage',
        component: () => import('../views/ai/EcommerceDetailPage.vue'),
        meta: { title: '电商详情页' }
      },
      {
        path: 'ecommerce-change-bg',
        name: 'EcommerceChangeBg',
        component: () => import('../views/ai/EcommerceChangeBg.vue'),
        meta: { title: '商品换背景' }
      },
      {
        path: 'ecommerce-white-bg',
        name: 'EcommerceWhiteBg',
        component: () => import('../views/ai/EcommerceWhiteBg.vue'),
        meta: { title: '商品白底图' }
      },
      {
        path: 'ecommerce-multi-view',
        name: 'EcommerceMultiView',
        component: () => import('../views/ai/EcommerceMultiView.vue'),
        meta: { title: '商品多视角图' }
      },
      // 发布中心：聚合各工作台的发布记录与失败重试
      {
        path: 'publish',
        name: 'PublishCenter',
        component: () => import('../views/publish/PublishCenter.vue'),
        meta: { title: '发布中心' }
      },
      // 资产中心：统一管理生成产物与上传素材
      {
        path: 'assets',
        name: 'AssetCenter',
        component: () => import('../views/assets/AssetCenter.vue'),
        meta: { title: '资产中心' }
      },
      // 工作流模板：把已成功的任务固化为可复用流程
      {
        path: 'workflows',
        name: 'WorkflowList',
        component: () => import('../views/workflows/WorkflowList.vue'),
        meta: { title: '工作流模板' }
      },
      // 一站式工作流 Agent：选择模板、填写一次需求、实时查看整套产物
      {
        path: 'workflows/agent',
        name: 'WorkflowAgentCatalog',
        component: () => import('../views/workflows/agent/WorkflowCatalog.vue'),
        meta: { title: '一键工作流', public: true }
      },
      {
        path: 'workflows/agent/runs',
        name: 'WorkflowAgentRuns',
        component: () => import('../views/workflows/agent/WorkflowRunList.vue'),
        meta: { title: '工作流运行历史' }
      },
      {
        path: 'workflows/agent/runs/:runId',
        name: 'WorkflowAgentRun',
        component: () => import('../views/workflows/agent/WorkflowRun.vue'),
        meta: { title: '工作流运行' }
      },
      {
        path: 'workflows/agent/:code',
        name: 'WorkflowAgentDetail',
        component: () => import('../views/workflows/agent/WorkflowDetail.vue'),
        meta: { title: '工作流详情', public: true }
      },
      {
        path: 'workflows/agent/:code/run',
        name: 'WorkflowAgentBrief',
        component: () => import('../views/workflows/agent/WorkflowBrief.vue'),
        meta: { title: '填写工作流需求' }
      },
      // 聚合工作台：按角色/场景汇聚入口
      {
        path: 'hubs/visual',
        name: 'HubVisual',
        component: () => import('../views/hubs/VisualStudio.vue'),
        meta: { title: '视觉创作台' }
      },
      {
        path: 'hubs/data',
        name: 'HubData',
        component: () => import('../views/hubs/DataWorkbench.vue'),
        meta: { title: '数据工作台' }
      },
      {
        path: 'hubs/compliance',
        name: 'HubCompliance',
        component: () => import('../views/hubs/ComplianceCenter.vue'),
        meta: { title: '合规中心' }
      },
      {
        path: 'hubs/account',
        name: 'HubAccount',
        component: () => import('../views/hubs/AccountCenter.vue'),
        meta: { title: '账号中心' }
      },
      {
        path: 'hubs/resources',
        name: 'HubResources',
        component: () => import('../views/hubs/ResourceCenter.vue'),
        meta: { title: '资源中心' }
      },
      {
        path: 'hubs/tasks',
        name: 'HubTasks',
        component: () => import('../views/hubs/TaskCenter.vue'),
        meta: { title: '任务中心' }
      },
      {
        path: 'hubs/docs',
        name: 'HubDocs',
        component: () => import('../views/hubs/DocCenter.vue'),
        meta: { title: '文档中心' }
      },
      {
        path: 'hubs/team',
        name: 'HubTeam',
        component: () => import('../views/hubs/TeamCenter.vue'),
        meta: { title: '团队中心' }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 全局页面访问埋点：只记录路径与标题，不阻塞导航
router.afterEach((to) => {
  track('page_view', { path: to.path, title: to.meta?.title || '' })
})

router.beforeEach(async (to) => {
  const token = localStorage.getItem('user_token')

  // 公开页面（login 等）
  if (to.meta.public) {
    if (to.path === '/login' && token) {
      return { path: '/home' }
    }
    return true
  }

  // 只读浏览页允许游客访问，其余页面未登录时统一弹出登录并回首页
  const GUEST_ONLY_PATHS = new Set([
    '/home',
    '/tasks-market',
    '/market',
    '/showcases',
    '/prompts-gallery',
    '/help',
    '/search'
  ])
  if (!token) {
    if (GUEST_ONLY_PATHS.has(to.path)) {
      return true
    }
    const authStore = useAuthStore()
    authStore.openAuthModal('login', to.fullPath)
    return { path: '/home' }
  }

  // 付费功能路由：进入前校验会员功能权限，无权限时引导升级
  if (to.meta.feature && to.path !== '/membership/upgrade') {
    const authStore = useAuthStore()
    // 功能权限未加载时先拉取，避免刷新页面后误判为无权限
    if (!authStore.featurePermissions || authStore.featurePermissions.length === 0) {
      try {
        await authStore.fetchFeaturePermissions()
      } catch (e) {
        /* 拉取失败时继续用已有权限判断 */
      }
    }
    const codes = authStore.allPermissions || []
    const feature = to.meta.feature
    const permissionCode = resolveFeaturePermission(feature)
    const allowed =
      codes.includes('*') ||
      codes.includes('user:marketing') ||
      codes.includes(feature) ||
      (permissionCode && codes.includes(permissionCode)) ||
      (permissionCode && !permissionCode.startsWith('user:') && codes.includes('user:' + permissionCode))
    if (!allowed) {
      ElMessage.warning('当前功能需要开通对应权益')
      return { path: '/membership/upgrade', query: { feature, from: to.fullPath } }
    }
  }

  return true
})

export default router
