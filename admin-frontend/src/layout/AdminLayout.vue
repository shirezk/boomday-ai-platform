<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useAuthStore } from '../store/auth'
import { getSystemStatus } from '../api/dashboard'
import { totpStatus, totpSetup, totpBind } from '../api/totp'
import { ElMessage } from 'element-plus'
import { Search, Plus, Menu, Bell, Star, Fold, Expand, Key } from '@element-plus/icons-vue'
import { useBreakpoint } from '../composables/useBreakpoint'

const router = useRouter()
const route = useRoute()
const store = useAuthStore()
const authStore = useAuthStore()
const { isMobile } = useBreakpoint()

const onlineUsers = ref(0)
const healthPercent = ref(100)
const sidebarVisible = ref(false)
const sidebarCollapsed = ref(false)
const quickActionsVisible = ref(false)

const quickActions = [
  {
    name: '用户管理',
    icon: 'User',
    action: () => {
      router.push('/users')
      quickActionsVisible.value = false
    }
  },
  {
    name: '任务审计',
    icon: 'Document',
    action: () => {
      router.push('/tasks')
      quickActionsVisible.value = false
    }
  },
  {
    name: 'LLM模型',
    icon: 'Cpu',
    action: () => {
      router.push('/llmModels')
      quickActionsVisible.value = false
    }
  },
  {
    name: '系统监控',
    icon: 'Monitor',
    action: () => {
      router.push('/monitor')
      quickActionsVisible.value = false
    }
  },
  {
    name: '会员管理',
    icon: 'GoldMedal',
    action: () => {
      router.push('/membership')
      quickActionsVisible.value = false
    }
  },
  {
    name: '财务中心',
    icon: 'Money',
    action: () => {
      router.push('/finance')
      quickActionsVisible.value = false
    }
  }
]

const favoritePages = ref([])
const isFavorited = computed(() => favoritePages.value.includes(activeMenu.value))

const toggleFavorite = () => {
  const path = activeMenu.value
  const idx = favoritePages.value.indexOf(path)
  if (idx > -1) {
    favoritePages.value.splice(idx, 1)
    ElMessage.info('已取消收藏')
  } else {
    favoritePages.value.push(path)
    ElMessage.success('已添加到收藏')
  }
}

const getFavoriteTitle = (path) => {
  const item = menuItems.find((m) => m.index === path)
  return item ? item.title : path
}

const goToFavorite = (path) => {
  router.push(path)
}
let statusTimer = null

const totpBindVisible = ref(false)
const totpBindLoading = ref(false)
const totpQrCode = ref('')
const totpSecret = ref('')
const totpBindCode = ref('')

async function checkTotpBound() {
  try {
    const res = await totpStatus()
    if (res.data && !res.data.bound) {
      await loadTotpSetup()
      totpBindVisible.value = true
    }
  } catch (e) {
    // ignore
  }
}

async function loadTotpSetup() {
  try {
    const res = await totpSetup({})
    totpSecret.value = res.data.secret
    totpQrCode.value = res.data.qrCode
  } catch (e) {
    // ignore
  }
}

async function confirmTotpBind() {
  if (!totpBindCode.value || totpBindCode.value.trim().length !== 6) {
    ElMessage.warning('请输入6位验证码')
    return
  }
  totpBindLoading.value = true
  try {
    await totpBind({
      secret: totpSecret.value,
      totpCode: totpBindCode.value.trim()
    })
    ElMessage.success('Google验证器绑定成功')
    totpBindVisible.value = false
    totpBindCode.value = ''
  } catch (e) {
    // ignore
  } finally {
    totpBindLoading.value = false
  }
}

async function loadSystemStatus() {
  try {
    const res = await getSystemStatus()
    if (res.data) {
      onlineUsers.value = res.data.onlineUsers || 0
      healthPercent.value = res.data.healthPercent != null ? res.data.healthPercent : 100
    }
  } catch (e) {
    // 静默失败，保持上次数据
  }
}

onMounted(async () => {
  if (!authStore.adminInfo) {
    try {
      await authStore.fetchMe()
    } catch (e) {
      authStore.logout()
      router.push('/login')
      return
    }
  }
  checkTotpBound()
  loadSystemStatus()
  statusTimer = setInterval(loadSystemStatus, 30000)
})

onUnmounted(() => {
  if (statusTimer) clearInterval(statusTimer)
})

const menuItems = [
  {
    index: '/dashboard',
    title: '仪表盘',
    icon: 'Odometer',
    perm: 'admin:dashboard:view',
    group: 'overview'
  },
  {
    index: '/dashboard/advanced',
    title: '数据看板',
    icon: 'DataAnalysis',
    perm: 'admin:data:view',
    group: 'overview'
  },
  { index: '/users', title: '用户管理', icon: 'User', perm: 'admin:users:view', group: 'identity' },
  {
    index: '/admins',
    title: '管理员管理',
    icon: 'Avatar',
    perm: 'admin:admins:view',
    group: 'identity'
  },
  {
    index: '/roles',
    title: '角色管理',
    icon: 'UserFilled',
    perm: 'admin:roles:view',
    group: 'identity'
  },
  {
    index: '/permissions',
    title: '权限管理',
    icon: 'Lock',
    perm: 'admin:roles:view',
    group: 'identity'
  },
  {
    index: '/apiKeys',
    title: 'API Key 管理',
    icon: 'Key',
    perm: 'admin:apiKeys:view',
    group: 'ai'
  },
  {
    index: '/prompts',
    title: '提示词配置',
    icon: 'ChatDotRound',
    perm: 'admin:prompts:view',
    group: 'ai'
  },
  {
    index: '/channels',
    title: '频道管理',
    icon: 'Menu',
    perm: 'admin:channel:view',
    group: 'ai'
  },
  {
    index: '/llmModels',
    title: 'LLM模型配置',
    icon: 'Cpu',
    perm: 'admin:llmModels:view',
    group: 'ai'
  },
  {
    index: '/voiceModels',
    title: '语音音色库',
    icon: 'Microphone',
    perm: 'admin:voice:view',
    group: 'ai'
  },
  {
    index: '/mailConfigs',
    title: '邮件配置',
    icon: 'Message',
    perm: 'admin:mailConfigs:view',
    group: 'ai'
  },
  {
    index: '/feature-points',
    title: '功能积分配置',
    icon: 'Coin',
    perm: 'admin:points:view',
    group: 'ai'
  },
  {
    index: '/cases',
    title: '案例库管理',
    icon: 'Collection',
    perm: 'admin:cases:view',
    group: 'content'
  },
  {
    index: '/tasks',
    title: '任务审计',
    icon: 'Document',
    perm: 'admin:tasks:view',
    group: 'content'
  },
  {
    index: '/audit',
    title: '内容审核',
    icon: 'CircleCheck',
    perm: 'admin:audit:view',
    group: 'content'
  },
  {
    index: '/audit-appeals',
    title: '审核申诉',
    icon: 'ChatLineSquare',
    perm: 'admin:audit:view',
    group: 'content'
  },
  {
    index: '/publish-audit',
    title: '发布审核',
    icon: 'Promotion',
    perm: 'admin:publish:view',
    group: 'content'
  },
  {
    index: '/prompt-experiments',
    title: 'Prompt实验',
    icon: 'DataAnalysis',
    perm: 'admin:prompts:view',
    group: 'content'
  },
  {
    index: '/content-safety',
    title: '内容安全',
    icon: 'Warning',
    perm: 'admin:safety:view',
    group: 'content'
  },
  {
    index: '/membership',
    title: '会员管理',
    icon: 'GoldMedal',
    perm: 'admin:membership:view',
    group: 'content'
  },
  {
    index: '/market-templates',
    title: '应用市场管理',
    icon: 'Goods',
    perm: 'admin:market:view',
    group: 'content'
  },
  {
    index: '/workflow-templates',
    title: '一键工作流模板',
    icon: 'MagicStick',
    perm: 'admin:workflow:view',
    group: 'content'
  },
  {
    index: '/integrations/mcp',
    title: 'MCP 配置',
    icon: 'Connection',
    perm: 'admin:mcp:view',
    group: 'integration'
  },
  {
    index: '/monitor',
    title: '系统监控',
    icon: 'Monitor',
    perm: 'admin:monitor:view',
    group: 'system'
  },
  {
    index: '/queue-monitor',
    title: '队列监控',
    icon: 'DataLine',
    perm: 'admin:queue:view',
    group: 'system'
  },
  {
    index: '/alerts',
    title: '告警中心',
    icon: 'Bell',
    perm: 'admin:alerts:view',
    group: 'system'
  },
  {
    index: '/logs',
    title: '操作日志',
    icon: 'Tickets',
    perm: 'admin:logs:view',
    group: 'system'
  },
  {
    index: '/finance',
    title: '财务中心',
    icon: 'Money',
    perm: 'admin:finance:view',
    group: 'system'
  },
  {
    index: '/finance/usage',
    title: '用量账单/预算',
    icon: 'Document',
    perm: 'admin:finance:view',
    group: 'system'
  },
  {
    index: '/finance/invoices',
    title: '发票管理',
    icon: 'Document',
    perm: 'admin:finance:view',
    group: 'system'
  },
  {
    index: '/tickets',
    title: '工单管理',
    icon: 'ChatDotRound',
    perm: 'admin:support:view',
    group: 'system'
  },
  {
    index: '/config-center',
    title: '配置中心',
    icon: 'Setting',
    perm: 'admin:config:view',
    group: 'system'
  },
  {
    index: '/payment-config',
    title: '支付配置',
    icon: 'Wallet',
    perm: 'admin:payment:view',
    group: 'system'
  }
]

const groupMeta = [
  { key: 'overview', label: '概览' },
  { key: 'identity', label: '用户与权限' },
  { key: 'ai', label: 'AI 配置' },
  { key: 'content', label: '内容运营' },
  { key: 'integration', label: '第三方集成' },
  { key: 'system', label: '系统' }
]

const visibleMenuItems = computed(() => {
  return menuItems.filter((item) => !item.perm || authStore.hasPermission(item.perm))
})

const visibleGroups = computed(() => {
  const map = {}
  for (const item of visibleMenuItems.value) {
    if (!map[item.group]) map[item.group] = []
    map[item.group].push(item)
  }
  return groupMeta.map((g) => ({ ...g, items: map[g.key] || [] })).filter((g) => g.items.length > 0)
})

const searchQuery = ref('')

const filteredGroups = computed(() => {
  const q = searchQuery.value.trim().toLowerCase()
  if (!q) return visibleGroups.value
  return visibleGroups.value
    .map((g) => ({
      ...g,
      items: g.items.filter((it) => it.title.toLowerCase().includes(q))
    }))
    .filter((g) => g.items.length > 0)
})

const activeMenu = computed(() => route.path)

const activeGroupKey = computed(() => {
  const active = menuItems.find((m) => m.index === activeMenu.value)
  return active ? active.group : 'overview'
})

const buildInitialCollapsed = () => {
  const obj = {}
  for (const g of groupMeta) {
    obj[g.key] = g.key !== activeGroupKey.value
  }
  return obj
}

const collapsedGroups = ref(buildInitialCollapsed())

watch(activeGroupKey, (key) => {
  if (collapsedGroups.value[key]) {
    collapsedGroups.value = { ...collapsedGroups.value, [key]: false }
  }
})

watch(searchQuery, (q) => {
  if (q.trim()) {
    const obj = {}
    for (const g of visibleGroups.value) {
      obj[g.key] = false
    }
    collapsedGroups.value = obj
  } else {
    collapsedGroups.value = buildInitialCollapsed()
  }
})

const toggleGroup = (key) => {
  collapsedGroups.value = { ...collapsedGroups.value, [key]: !collapsedGroups.value[key] }
}

const goMenu = (index) => {
  router.push(index)
  if (isMobile.value) sidebarVisible.value = false
}

const onLogout = () => {
  store.logout()
  router.push('/login')
}

const pageTitle = computed(() => {
  const item = menuItems.find((m) => m.index === activeMenu.value)
  return item ? item.title : ''
})

const activeGroupLabel = computed(() => {
  const active = menuItems.find((m) => m.index === activeMenu.value)
  if (!active) return ''
  const group = groupMeta.find((g) => g.key === active.group)
  return group ? group.label : ''
})

const currentDate = computed(() => {
  const now = new Date()
  return now.toLocaleDateString('zh-CN', {
    year: 'numeric',
    month: 'long',
    day: 'numeric',
    weekday: 'long'
  })
})

const toggleSidebar = () => {
  sidebarCollapsed.value = !sidebarCollapsed.value
}
</script>

<template>
  <div class="layout">
    <aside v-if="!isMobile" class="sidebar" :class="{ 'is-collapsed': sidebarCollapsed }">
      <div class="sidebar-inner">
        <div class="logo">
          <div class="logo-mark">
            <span class="logo-letter">M</span>
          </div>
          <div v-if="!sidebarCollapsed" class="logo-content">
            <span class="logo-text">MARKETGEN</span>
            <span class="logo-subtitle">管理控制台</span>
          </div>
        </div>

        <div class="sidebar-divider"></div>

        <div v-if="!sidebarCollapsed" class="search-wrap">
          <div class="search-box">
            <el-icon class="search-icon"><Search /></el-icon>
            <input
              v-model="searchQuery"
              class="search-input"
              placeholder="搜索菜单..."
              type="text"
            />
          </div>
        </div>

        <nav class="menu">
          <div v-for="g in filteredGroups" :key="g.key" class="group">
            <div v-if="!sidebarCollapsed" class="group-head" @click="toggleGroup(g.key)">
              <span class="group-label">{{ g.label }}</span>
            </div>
            <div
              class="group-items"
              :class="{ collapsed: collapsedGroups[g.key] && !sidebarCollapsed }"
            >
              <div class="group-items-inner">
                <div
                  v-for="item in g.items"
                  :key="item.index"
                  class="menu-item"
                  :class="{ active: activeMenu === item.index }"
                  :title="sidebarCollapsed ? item.title : ''"
                  @click="goMenu(item.index)"
                >
                  <el-icon class="menu-icon">
                    <component :is="item.icon" />
                  </el-icon>
                  <span v-if="!sidebarCollapsed" class="menu-text">{{ item.title }}</span>
                </div>
              </div>
            </div>
          </div>
        </nav>

        <div v-if="!sidebarCollapsed" class="sidebar-foot">
          <div class="foot-status">
            <div class="status-indicator">
              <div class="status-dot" :class="{ warn: healthPercent < 90 }"></div>
              <span class="status-value">{{ healthPercent }}%</span>
            </div>
            <span class="status-label">系统健康度</span>
          </div>
          <div class="foot-meta">
            <span class="foot-version">v2.0</span>
            <span class="foot-sep">—</span>
            <span class="foot-build">Standard Build</span>
          </div>
        </div>
      </div>
    </aside>

    <el-drawer
      v-if="isMobile"
      v-model="sidebarVisible"
      direction="ltr"
      size="280px"
      :with-header="false"
      class="mobile-sidebar-drawer"
    >
      <div class="sidebar mobile-sidebar">
        <div class="sidebar-inner">
          <div class="logo">
            <div class="logo-mark">
              <span class="logo-letter">M</span>
            </div>
            <div class="logo-content">
              <span class="logo-text">MARKETGEN</span>
              <span class="logo-subtitle">管理控制台</span>
            </div>
          </div>
          <div class="sidebar-divider"></div>
          <div class="search-wrap">
            <div class="search-box">
              <el-icon class="search-icon"><Search /></el-icon>
              <input
                v-model="searchQuery"
                class="search-input"
                placeholder="搜索菜单..."
                type="text"
              />
            </div>
          </div>
          <nav class="menu">
            <div v-for="g in filteredGroups" :key="g.key" class="group">
              <div class="group-head" @click="toggleGroup(g.key)">
                <span class="group-label">{{ g.label }}</span>
              </div>
              <div class="group-items" :class="{ collapsed: collapsedGroups[g.key] }">
                <div class="group-items-inner">
                  <div
                    v-for="item in g.items"
                    :key="item.index"
                    class="menu-item"
                    :class="{ active: activeMenu === item.index }"
                    @click="goMenu(item.index)"
                  >
                    <el-icon class="menu-icon">
                      <component :is="item.icon" />
                    </el-icon>
                    <span class="menu-text">{{ item.title }}</span>
                  </div>
                </div>
              </div>
            </div>
          </nav>
        </div>
      </div>
    </el-drawer>

    <div class="main">
      <header class="header">
        <div class="header-top">
          <div class="header-top-left">
            <button
              v-if="isMobile"
              class="mobile-menu-btn"
              aria-label="打开菜单"
              @click="sidebarVisible = true"
            >
              <el-icon><Menu /></el-icon>
            </button>
            <button
              v-else
              class="sidebar-toggle-btn"
              :title="sidebarCollapsed ? '展开侧边栏' : '收起侧边栏'"
              @click="toggleSidebar"
            >
              <el-icon><component :is="sidebarCollapsed ? 'Expand' : 'Fold'" /></el-icon>
            </button>
            <div class="header-meta">
              <span class="header-date">{{ currentDate }}</span>
            </div>
          </div>
          <div class="header-top-right">
            <span class="header-online">{{ onlineUsers }} 位用户在线</span>
            <button class="icon-btn notif-btn" title="通知中心">
              <el-icon><Bell /></el-icon>
              <span class="badge-dot"></span>
            </button>
          </div>
        </div>

        <div class="header-main">
          <div class="header-title-section">
            <div class="breadcrumb-bar">
              <span class="crumb-group">{{ activeGroupLabel }}</span>
              <span class="crumb-sep">/</span>
              <span class="crumb-current">{{ pageTitle }}</span>
            </div>
          </div>

          <div class="header-actions">
            <button
              class="icon-btn fav-btn"
              :class="{ 'is-fav': isFavorited }"
              :title="isFavorited ? '取消收藏' : '收藏此页面'"
              @click="toggleFavorite"
            >
              <el-icon><Star :fill="isFavorited ? 'currentColor' : 'none'" /></el-icon>
            </button>

            <el-popover
              v-model:visible="quickActionsVisible"
              placement="bottom-end"
              trigger="click"
              :width="300"
              popper-class="quick-action-popover"
            >
              <template #reference>
                <button class="quick-action-btn">
                  <span class="qa-btn-label">快速入口</span>
                  <el-icon><Plus /></el-icon>
                </button>
              </template>
              <div class="quick-action-panel">
                <div class="qa-header">
                  <span class="qa-title">常用功能</span>
                </div>
                <div class="qa-grid">
                  <div
                    v-for="action in quickActions"
                    :key="action.name"
                    class="qa-item"
                    @click="action.action"
                  >
                    <el-icon class="qa-icon"><component :is="action.icon" /></el-icon>
                    <span class="qa-name">{{ action.name }}</span>
                  </div>
                </div>
              </div>
            </el-popover>

            <div class="user-profile" @click="router.push('/profile')">
              <div class="user-avatar">
                {{ (store.adminInfo?.username || 'A').charAt(0).toUpperCase() }}
              </div>
              <div class="user-info">
                <span class="user-name">{{
                  store.adminInfo?.nickname || store.adminInfo?.username || '管理员'
                }}</span>
                <span class="user-role">超级管理员</span>
              </div>
              <button class="logout-btn" title="退出登录" @click.stop="onLogout">
                <el-icon><SwitchButton /></el-icon>
              </button>
            </div>
          </div>
        </div>
      </header>

      <div class="content">
        <router-view v-slot="{ Component }">
          <transition name="fade-slide" mode="out-in">
            <component :is="Component" :key="$route.fullPath" />
          </transition>
        </router-view>
      </div>

      <footer class="footer">
        <div class="footer-inner">
          <div class="footer-col">
            <span class="footer-brand">MARKETGEN</span>
            <span class="footer-tag">AI Content Platform</span>
          </div>
          <div class="footer-col footer-center">
            <span class="footer-text">蜀ICP备2026040190号</span>
          </div>
          <div class="footer-col footer-right">
            <span class="footer-text">© 2026 Standard Edition</span>
          </div>
        </div>
      </footer>
    </div>
  </div>

  <el-dialog
    v-model="totpBindVisible"
    title="绑定 Google 验证器"
    width="480px"
    class="std-dialog"
    destroy-on-close
    :close-on-click-modal="false"
    :show-close="false"
    align-center
  >
    <div style="text-align: center">
      <p style="color: var(--el-text-color-regular); margin-bottom: 16px">
        为保障账户安全，请绑定 Google Authenticator
      </p>
      <div v-if="totpQrCode" style="display: flex; justify-content: center; margin-bottom: 12px">
        <img
          :src="totpQrCode"
          alt="QR"
          style="width: 180px; height: 180px; border: 1px solid var(--ds-border)"
        />
      </div>
      <div style="margin-bottom: 16px; padding: 12px; border: 1px solid var(--ds-border-light)">
        <span style="font-size: 12px; color: var(--el-text-color-secondary)"
          >无法扫码？手动输入密钥：</span
        >
        <code
          style="
            font-family: monospace;
            font-size: 13px;
            color: var(--ds-text);
            word-break: break-all;
            display: block;
            margin-top: 6px;
          "
          >{{ totpSecret }}</code
        >
      </div>
      <el-input
        v-model="totpBindCode"
        placeholder="输入App上显示的6位验证码"
        size="large"
        maxlength="6"
        style="margin-bottom: 8px"
        @keyup.enter="confirmTotpBind"
      >
        <template #prefix
          ><el-icon><Key /></el-icon
        ></template>
      </el-input>
    </div>
    <template #footer>
      <el-button @click="totpBindVisible = false">取消</el-button>
      <el-button type="primary" :loading="totpBindLoading" @click="confirmTotpBind">绑定</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.layout {
  display: flex;
  height: 100vh;
  background: var(--ds-bg-page);
  position: relative;
  overflow: hidden;
}

/* ========== Sidebar ========== */
.sidebar {
  width: 260px;
  position: relative;
  z-index: 10;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  background: var(--ds-bg-sidebar);
  border-right: 1px solid var(--ds-border);
  transition: width 0.35s cubic-bezier(0.4, 0, 0.2, 1);
  box-shadow: 2px 0 20px rgba(26, 24, 20, 0.04);
}

.sidebar.is-collapsed {
  width: 72px;
}

.sidebar-inner {
  display: flex;
  flex-direction: column;
  height: 100%;
  position: relative;
  z-index: 1;
}

.logo {
  padding: 28px 24px 22px;
  display: flex;
  align-items: center;
  gap: 14px;
  flex-shrink: 0;
  position: relative;
}

.logo-mark {
  width: 42px;
  height: 42px;
  background: linear-gradient(135deg, var(--ds-primary) 0%, var(--ds-primary-dark) 100%);
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
  flex-shrink: 0;
  border-radius: 12px;
  box-shadow: 0 4px 12px rgba(212, 168, 87, 0.35);
}

.logo-letter {
  font-family: var(--ds-font-display);
  font-size: 22px;
  font-weight: 700;
  color: #fff;
  letter-spacing: -0.02em;
  font-style: italic;
}

.logo-content {
  display: flex;
  flex-direction: column;
  gap: 2px;
  flex: 1;
  min-width: 0;
}

.logo-text {
  font-size: 18px;
  font-weight: 800;
  color: var(--ds-text);
  letter-spacing: 0.08em;
  line-height: 1;
  font-family: var(--ds-font-display);
}

.logo-subtitle {
  font-size: 11px;
  font-weight: 400;
  color: var(--ds-text-tertiary);
  letter-spacing: 0.02em;
  line-height: 1;
  font-style: normal;
  font-family: var(--ds-font-body);
}

.sidebar-divider {
  height: 1px;
  background: var(--ds-border);
  margin: 0 24px;
  position: relative;
}

.sidebar-divider::after {
  content: '';
  position: absolute;
  left: 0;
  top: -1px;
  width: 48px;
  height: 3px;
  background: linear-gradient(90deg, var(--ds-primary) 0%, var(--ds-primary-light) 100%);
  border-radius: 0 3px 3px 0;
}

.search-wrap {
  padding: 18px 24px 12px;
  flex-shrink: 0;
}

.search-box {
  position: relative;
  background: var(--ds-bg-page);
  border-radius: var(--ds-radius-sm);
  padding: 0 12px;
  transition: all 0.2s ease;
  border: 1px solid transparent;
}

.search-box:focus-within {
  border-color: var(--ds-primary);
  background: var(--ds-bg);
  box-shadow: 0 0 0 4px rgba(212, 168, 87, 0.12);
}

.search-icon {
  position: absolute;
  left: 12px;
  top: 50%;
  transform: translateY(-50%);
  color: var(--ds-text-tertiary);
  width: 16px;
  height: 16px;
  pointer-events: none;
}

.search-input {
  width: 100%;
  height: 38px;
  border: none;
  background: transparent;
  padding: 0 0 0 28px;
  font-size: 13px;
  color: var(--ds-text);
  font-family: var(--ds-font-body);
  outline: none;
}

.search-input::placeholder {
  color: var(--ds-text-tertiary);
}

/* ========== Menu ========== */
.menu {
  flex: 1;
  padding: 4px 18px 16px;
  overflow-y: auto;
  overflow-x: hidden;
}

.menu::-webkit-scrollbar {
  width: 3px;
}

.menu::-webkit-scrollbar-track {
  background: transparent;
}

.menu::-webkit-scrollbar-thumb {
  background: rgba(26, 26, 26, 0.1);
  border-radius: 1px;
}

.group {
  margin-bottom: 8px;
}

.group-head {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 14px 8px 8px;
  cursor: pointer;
  user-select: none;
  transition: opacity 0.15s ease;
}

.group-head:hover {
  opacity: 0.7;
}

.group-label {
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.12em;
  color: var(--ds-text);
  text-transform: none;
  font-family: var(--ds-font-display);
}

.group-items {
  max-height: 1500px;
  overflow: hidden;
  transition:
    max-height 0.35s cubic-bezier(0.22, 0.61, 0.36, 1),
    opacity 0.2s ease;
  opacity: 1;
}

.group-items.collapsed {
  max-height: 0;
  opacity: 0;
}

.group-items-inner {
  padding: 2px 0 6px;
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.menu-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 14px;
  color: var(--ds-text-secondary);
  font-size: 13.5px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1);
  position: relative;
  font-family: var(--ds-font-body);
  border-radius: var(--ds-radius-sm);
  margin: 2px 0;
}

.sidebar.is-collapsed .menu-item {
  justify-content: center;
  padding: 10px;
}

.menu-item:hover {
  color: var(--ds-primary-dark);
  background: rgba(212, 168, 87, 0.1);
  transform: translateX(2px);
}

.menu-item.active {
  color: var(--ds-primary-dark);
  font-weight: 600;
  background: linear-gradient(135deg, rgba(212, 168, 87, 0.15) 0%, rgba(212, 168, 87, 0.08) 100%);
  box-shadow: 0 2px 8px rgba(212, 168, 87, 0.15);
}

.menu-item.active::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 3px;
  height: 18px;
  background: linear-gradient(180deg, var(--ds-primary) 0%, var(--ds-primary-dark) 100%);
  border-radius: 0 3px 3px 0;
}

.menu-icon {
  width: 16px;
  height: 16px;
  flex-shrink: 0;
}

.menu-text {
  flex: 1;
  line-height: 1;
}

.sidebar-foot {
  padding: 16px 24px 20px;
  border-top: 1px solid var(--ds-border-light);
  flex-shrink: 0;
}

.foot-status {
  margin-bottom: 10px;
}

.status-indicator {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}

.status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--ds-success);
  flex-shrink: 0;
}

.status-dot.warn {
  background: var(--ds-warning);
}

.status-value {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-text);
  font-family: var(--ds-font-display);
  line-height: 1;
}

.status-label {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  font-style: normal;
  letter-spacing: 0.05em;
  display: block;
}

.foot-meta {
  display: flex;
  align-items: center;
  gap: 6px;
}

.foot-version {
  font-size: 11px;
  color: var(--ds-text-secondary);
  font-weight: 600;
  letter-spacing: 0.05em;
}

.foot-sep {
  color: var(--ds-border);
}

.foot-build {
  font-size: 10px;
  color: var(--ds-text-tertiary);
  font-style: normal;
  letter-spacing: 0.05em;
}

/* ========== Main ========== */
.main {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  min-width: 0;
  position: relative;
  z-index: 1;
}

/* ========== Header ========== */
.header {
  background: var(--ds-bg);
  border-bottom: 1px solid var(--ds-border);
  padding: 0 40px;
  flex-shrink: 0;
  position: sticky;
  top: 0;
  z-index: 100;
}

.header-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 0 8px;
  border-bottom: 1px solid var(--ds-border-light);
}

.header-top-left {
  display: flex;
  align-items: center;
  gap: 14px;
}

.sidebar-toggle-btn {
  width: 36px;
  height: 36px;
  border: 1px solid var(--ds-border);
  background: var(--ds-bg-elevated);
  color: var(--ds-text-secondary);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1);
  flex-shrink: 0;
  font-size: 16px;
  border-radius: var(--ds-radius-sm);
}

.sidebar-toggle-btn:hover {
  border-color: var(--ds-primary);
  color: var(--ds-primary);
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(212, 168, 87, 0.2);
}

.header-meta {
  display: flex;
  align-items: center;
  gap: 8px;
}

.header-date {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  font-style: normal;
  letter-spacing: 0.02em;
}

.header-dot {
  color: var(--ds-border);
}

.header-top-right {
  display: flex;
  align-items: center;
  gap: 16px;
}

.header-online {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  font-style: normal;
}

.icon-btn {
  position: relative;
  width: 36px;
  height: 36px;
  border: 1px solid var(--ds-border);
  background: var(--ds-bg-elevated);
  color: var(--ds-text-secondary);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1);
  font-size: 16px;
  flex-shrink: 0;
  border-radius: var(--ds-radius-sm);
}

.icon-btn:hover {
  border-color: var(--ds-primary);
  color: var(--ds-primary);
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(212, 168, 87, 0.2);
}

.icon-btn.is-fav {
  color: var(--ds-primary);
  border-color: var(--ds-primary);
  background: rgba(212, 168, 87, 0.08);
}

.badge-dot {
  position: absolute;
  top: 6px;
  right: 6px;
  width: 6px;
  height: 6px;
  background: var(--ds-primary);
  border-radius: 50%;
  border: 1px solid #fff;
}

.header-main {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  padding: 24px 0 20px;
  gap: 32px;
}

.header-title-section {
  min-width: 0;
  flex: 1;
}

.breadcrumb-bar {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 10px;
}

.crumb-group {
  font-size: 11px;
  font-weight: 600;
  color: var(--ds-text-tertiary);
  letter-spacing: 0.02em;
  text-transform: none;
}

.crumb-sep {
  font-size: 11px;
  color: var(--ds-border);
}

.crumb-current {
  font-size: 11px;
  font-weight: 600;
  color: var(--ds-primary);
  letter-spacing: 0.02em;
  text-transform: none;
}

.page-title {
  font-size: 36px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 6px 0;
  font-family: var(--ds-font-display);
  letter-spacing: -0.02em;
  line-height: 1.1;
}

.page-subtitle {
  font-size: 13px;
  color: var(--ds-text-tertiary);
  margin: 0;
  font-family: var(--ds-font-body);
}

.page-subtitle em {
  color: var(--ds-text-secondary);
  font-style: normal;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
}

.fav-btn {
  /* inherits .icon-btn */
}

.quick-action-btn {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 20px;
  height: 38px;
  border: 1px solid var(--ds-primary);
  background: linear-gradient(135deg, var(--ds-primary) 0%, var(--ds-primary-dark) 100%);
  color: #fff;
  cursor: pointer;
  font-size: 13px;
  font-weight: 600;
  transition: all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1);
  font-family: var(--ds-font-body);
  letter-spacing: 0.02em;
  border-radius: var(--ds-radius-sm);
  box-shadow: 0 4px 12px rgba(212, 168, 87, 0.35);
}

.quick-action-btn:hover {
  transform: translateY(-1px);
  box-shadow: 0 8px 20px rgba(212, 168, 87, 0.45);
}

.qa-btn-label {
  font-weight: 500;
}

.quick-action-panel {
  padding: 4px;
}

.qa-header {
  padding: 14px 16px 10px;
  border-bottom: 1px solid var(--ds-border-light);
  margin-bottom: 4px;
}

.qa-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text);
  font-family: var(--ds-font-display);
  display: block;
}

.qa-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 4px;
  padding: 8px;
}

.qa-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 14px 8px;
  cursor: pointer;
  transition: all 0.15s ease;
  border: 1px solid transparent;
}

.qa-item:hover {
  background: var(--ds-bg-page);
  border-color: var(--ds-border-light);
}

.qa-icon {
  width: 20px;
  height: 20px;
  color: var(--ds-text-secondary);
}

.qa-name {
  font-size: 11px;
  font-weight: 500;
  color: var(--ds-text);
  text-align: center;
  line-height: 1.2;
}

.user-profile {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 14px 6px 6px;
  border: 1px solid var(--ds-border);
  cursor: pointer;
  transition: all 0.22s cubic-bezier(0.22, 0.61, 0.36, 1);
  border-radius: var(--ds-radius-sm);
  background: var(--ds-bg-elevated);
}

.user-profile:hover {
  border-color: var(--ds-primary);
  box-shadow: 0 4px 12px rgba(212, 168, 87, 0.2);
  transform: translateY(-1px);
}

.user-avatar {
  width: 34px;
  height: 34px;
  background: linear-gradient(135deg, var(--ds-primary) 0%, var(--ds-primary-dark) 100%);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 600;
  flex-shrink: 0;
  font-family: var(--ds-font-display);
  font-style: normal;
  border-radius: 10px;
  box-shadow: 0 2px 8px rgba(212, 168, 87, 0.3);
}

.user-info {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.user-name {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--ds-text);
  line-height: 1.2;
  font-family: var(--ds-font-display);
}

.user-role {
  font-size: 10px;
  color: var(--ds-text-tertiary);
  line-height: 1;
  font-style: normal;
  letter-spacing: 0;
}

.logout-btn {
  width: 28px;
  height: 28px;
  border: none;
  background: transparent;
  color: var(--ds-text-tertiary);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.2s ease;
  flex-shrink: 0;
}

.logout-btn:hover {
  color: var(--ds-danger);
}

/* ========== Content ========== */
.content {
  flex: 1;
  overflow-y: auto;
  padding: 24px 32px;
}

.content::-webkit-scrollbar {
  width: 5px;
}

.content::-webkit-scrollbar-track {
  background: transparent;
}

.content::-webkit-scrollbar-thumb {
  background: rgba(26, 26, 26, 0.12);
  border-radius: 2px;
}

.content::-webkit-scrollbar-thumb:hover {
  background: rgba(26, 26, 26, 0.2);
}

/* ========== Footer ========== */
.footer {
  flex-shrink: 0;
  background: var(--ds-bg);
  border-top: 1px solid var(--ds-border);
  padding: 16px 0;
}

.footer-inner {
  max-width: 1400px;
  margin: 0 auto;
  padding: 0 40px;
  display: grid;
  grid-template-columns: 1fr 1fr 1fr;
  align-items: center;
  gap: 16px;
}

.footer-col {
  display: flex;
  align-items: center;
  gap: 10px;
}

.footer-center {
  justify-content: center;
}

.footer-right {
  justify-content: flex-end;
}

.footer-brand {
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text);
  letter-spacing: 0.12em;
  font-family: var(--ds-font-display);
}

.footer-tag {
  font-size: 10px;
  color: var(--ds-text-tertiary);
  font-style: normal;
  letter-spacing: 0.05em;
}

.footer-text {
  font-size: 11px;
  color: var(--ds-text-tertiary);
  font-style: normal;
}

/* ========== Transitions ========== */
.fade-slide-enter-active,
.fade-slide-leave-active {
  transition: all 0.35s cubic-bezier(0.22, 0.61, 0.36, 1);
}

.fade-slide-enter-from {
  opacity: 0;
  transform: translateY(12px);
}

.fade-slide-leave-to {
  opacity: 0;
  transform: translateY(-12px);
}

/* ========== Mobile ========== */
.mobile-menu-btn {
  display: none;
  background: transparent;
  border: none;
  cursor: pointer;
  padding: 6px;
  font-size: 20px;
  color: var(--ds-text);
}

.mobile-sidebar {
  width: 100% !important;
  height: 100% !important;
}

@media (max-width: 1024px) {
  .header-online {
    display: none;
  }
  .content {
    padding: 24px 28px;
  }
  .header {
    padding: 0 28px;
  }
  .footer-inner {
    padding: 0 28px;
  }
  .page-title {
    font-size: 28px;
  }
}

@media (max-width: 768px) {
  .mobile-menu-btn {
    display: flex;
    align-items: center;
  }
  .header {
    padding: 0 16px;
  }
  .header-main {
    flex-direction: column;
    align-items: flex-start;
    gap: 16px;
    padding: 16px 0;
  }
  .page-title {
    font-size: 24px;
  }
  .page-subtitle {
    display: none;
  }
  .content {
    padding: 16px !important;
  }
  .user-info {
    display: none;
  }
  .header-meta {
    display: none;
  }
  .quick-action-btn .qa-btn-label {
    display: none;
  }
  .quick-action-btn {
    padding: 0 10px;
  }
  .footer-inner {
    grid-template-columns: 1fr;
    gap: 8px;
    text-align: center;
  }
  .footer-col,
  .footer-right {
    justify-content: center;
  }
}

@media (max-width: 480px) {
  .header {
    padding: 0 12px;
  }
  .content {
    padding: 12px !important;
  }
}
</style>
