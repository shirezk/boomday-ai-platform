import { createRouter, createWebHistory } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../store/auth'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('../views/Login.vue'),
    meta: { public: true }
  },
  {
    path: '/',
    component: () => import('../layout/AdminLayout.vue'),
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('../views/Dashboard.vue'),
        meta: { title: '仪表盘', permission: 'admin:dashboard:view' }
      },
      {
        path: 'users',
        name: 'Users',
        component: () => import('../views/Users.vue'),
        meta: { title: '用户管理', permission: 'admin:users:view' }
      },
      {
        path: 'users/:id',
        name: 'UserDetail',
        component: () => import('../views/UserDetail.vue'),
        meta: { title: '用户详情', permission: 'admin:users:view' }
      },
      {
        path: 'permissions',
        name: 'Permissions',
        component: () => import('../views/Permissions.vue'),
        meta: { title: '权限管理', permission: 'admin:roles:view' }
      },
      {
        path: 'admins',
        name: 'Admins',
        component: () => import('../views/Admins.vue'),
        meta: { title: '管理员管理', permission: 'admin:admins:view' }
      },
      {
        path: 'roles',
        name: 'Roles',
        component: () => import('../views/Roles.vue'),
        meta: { title: '角色管理', permission: 'admin:roles:view' }
      },
      {
        path: 'apiKeys',
        name: 'ApiKeys',
        component: () => import('../views/ApiKeys.vue'),
        meta: { title: 'API Key 管理', permission: 'admin:apiKeys:view' }
      },
      {
        path: 'prompts',
        name: 'Prompts',
        component: () => import('../views/Prompts.vue'),
        meta: { title: '提示词配置', permission: 'admin:prompts:view' }
      },
      {
        path: 'channels',
        name: 'Channels',
        component: () => import('../views/ChannelManage.vue'),
        meta: { title: '频道管理', icon: 'Menu', permission: 'admin:channel:view' }
      },
      {
        path: 'llmModels',
        name: 'LlmModels',
        component: () => import('../views/LlmModels.vue'),
        meta: { title: 'LLM模型配置', permission: 'admin:llmModels:view' }
      },
      {
        path: 'mailConfigs',
        name: 'MailConfigs',
        component: () => import('../views/MailConfigs.vue'),
        meta: { title: '邮件配置', permission: 'admin:mailConfigs:view' }
      },
      {
        path: 'cases',
        name: 'Cases',
        component: () => import('../views/Cases.vue'),
        meta: { title: '案例库管理', permission: 'admin:cases:view' }
      },
      {
        path: 'tasks',
        name: 'Tasks',
        component: () => import('../views/Tasks.vue'),
        meta: { title: '任务审计', permission: 'admin:tasks:view' }
      },
      {
        path: 'monitor',
        name: 'Monitor',
        component: () => import('../views/Monitor.vue'),
        meta: { title: '系统监控', permission: 'admin:monitor:view' }
      },
      {
        path: 'membership',
        name: 'Membership',
        component: () => import('../views/membership/MembershipManage.vue'),
        meta: { title: '会员管理', permission: 'admin:membership:view' }
      },
      {
        path: 'audit',
        name: 'AuditReview',
        component: () => import('../views/audit/AuditReview.vue'),
        meta: { title: '内容审核', permission: 'admin:audit:view' }
      },
      {
        path: 'audit-appeals',
        name: 'AuditAppealManage',
        component: () => import('../views/audit/AppealManage.vue'),
        meta: { title: '审核申诉', permission: 'admin:audit:view' }
      },
      {
        path: 'publish-audit',
        name: 'PublishAudit',
        component: () => import('../views/audit/PublishAudit.vue'),
        meta: { title: '发布审核', permission: 'admin:publish:view' }
      },
      {
        path: 'prompt-experiments',
        name: 'PromptExperiments',
        component: () => import('../views/prompt/PromptExperiments.vue'),
        meta: { title: 'Prompt实验', permission: 'admin:prompts:view' }
      },
      {
        path: 'voiceModels',
        name: 'VoiceModels',
        component: () => import('../views/voice/VoiceModelManage.vue'),
        meta: { title: '语音音色库', permission: 'admin:voice:view' }
      },
      {
        path: 'dashboard/advanced',
        name: 'DashboardAdvanced',
        component: () => import('../views/dashboard/DashboardAdvanced.vue'),
        meta: { title: '数据看板', permission: 'admin:data:view' }
      },
      {
        path: 'finance',
        name: 'FinanceCenter',
        component: () => import('../views/finance/FinanceCenter.vue'),
        meta: { title: '财务中心', permission: 'admin:finance:view' }
      },
      {
        path: 'finance/usage',
        name: 'UsageBilling',
        component: () => import('../views/finance/UsageBilling.vue'),
        meta: { title: '用量账单/预算', permission: 'admin:finance:view' }
      },
      {
        path: 'finance/invoices',
        name: 'InvoiceManagement',
        component: () => import('../views/finance/InvoiceManagement.vue'),
        meta: { title: '发票管理', permission: 'admin:finance:view' }
      },
      {
        path: 'tickets',
        name: 'TicketManagement',
        component: () => import('../views/support/TicketManagement.vue'),
        meta: { title: '工单管理', permission: 'admin:support:view' }
      },
      {
        path: 'alerts',
        name: 'AlertCenter',
        component: () => import('../views/monitor/AlertCenter.vue'),
        meta: { title: '告警中心', permission: 'admin:alerts:view' }
      },
      {
        path: 'queue-monitor',
        name: 'QueueMonitor',
        component: () => import('../views/queue/QueueMonitor.vue'),
        meta: { title: '队列监控', permission: 'admin:queue:view' }
      },
      {
        path: 'logs',
        name: 'OperationLog',
        component: () => import('../views/log/OperationLog.vue'),
        meta: { title: '操作日志', permission: 'admin:logs:view' }
      },
      {
        path: 'content-safety',
        name: 'ContentSafety',
        component: () => import('../views/safety/ContentSafety.vue'),
        meta: { title: '内容安全', permission: 'admin:safety:view' }
      },
      {
        path: 'config-center',
        name: 'ConfigCenter',
        component: () => import('../views/config/ConfigCenter.vue'),
        meta: { title: '配置中心', permission: 'admin:config:view' }
      },
      {
        path: 'feature-points',
        name: 'FeaturePoints',
        component: () => import('../views/FeaturePoints.vue'),
        meta: { title: '功能积分配置', permission: 'admin:points:view' }
      },
      {
        path: 'payment-config',
        name: 'PaymentConfig',
        component: () => import('../views/PaymentConfig.vue'),
        meta: { title: '支付配置', permission: 'admin:payment:view' }
      },
      {
        path: 'market-templates',
        name: 'MarketTemplateManage',
        component: () => import('../views/market/MarketTemplateManage.vue'),
        meta: { title: '应用市场管理', permission: 'admin:market:view' }
      },
      {
        path: 'workflow-templates',
        name: 'WorkflowTemplateManage',
        component: () => import('../views/workflow/WorkflowTemplateManage.vue'),
        meta: { title: '一键工作流模板', permission: 'admin:workflow:view' }
      },
      {
        path: 'integrations/mcp',
        name: 'McpConfig',
        component: () => import('../views/integrations/McpConfig.vue'),
        meta: { title: 'MCP 集成配置', permission: 'admin:mcp:view' }
      },
      {
        path: 'profile',
        name: 'Profile',
        component: () => import('../views/Profile.vue'),
        meta: { title: '个人信息' }
      },
      {
        path: '403',
        name: 'Forbidden',
        component: () => import('../views/Forbidden.vue'),
        meta: { title: '无访问权限' }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/dashboard'
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  const token = localStorage.getItem('admin_token') || auth.token

  if (to.meta.public) {
    return true
  }

  if (!token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  // 刷新页面后 adminInfo 丢失，需先恢复权限再校验页面权限
  if (!auth.adminInfo) {
    try {
      await auth.fetchMe()
    } catch (e) {
      auth.logout()
      return { path: '/login', query: { redirect: to.fullPath } }
    }
  }

  const required = to.meta.permission
  if (required && !auth.hasPermission(required)) {
    ElMessage.warning('当前账号无权访问该页面')
    return { path: '/403' }
  }

  return true
})

export default router
