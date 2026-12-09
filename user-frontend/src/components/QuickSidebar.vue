<script setup>
import { ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Coin } from '@element-plus/icons-vue'
import { useAuthStore } from '../store/auth'
import { useFeaturePermission } from '../composables/useFeaturePermission'

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()
const { hasFeature } = useFeaturePermission()

// 与顶部导航共用同一份权限映射，避免快捷侧栏绕过权限校验
const PERMISSION_BY_ROUTE = {
  '/ai-image': 'user:ai_image',
  '/ai-video': 'user:ai_video',
  '/video-agent': 'user:ai_video',
  '/ecommerce-product-set': 'user:ecommerce:product_set',
  '/ecommerce-white-bg': 'user:ecommerce:white_bg',
  '/ecommerce-change-bg': 'user:ecommerce:change_bg',
  '/ecommerce-multi-view': 'user:ecommerce:multi_view',
  '/ecommerce-detail-page': 'user:ecommerce:detail_page',
  '/ecommerce-aplus': 'user:ecommerce:aplus',
  '/ecommerce-wearing': 'user:ecommerce:wearing',
  '/ecommerce-hit-replica': 'user:ecommerce:replica',
  '/chatbot/chat': 'chatbot:use',
  '/ai-agent': 'aiagent:use'
}

const isDisabled = (item) => {
  const perm = PERMISSION_BY_ROUTE[item.route]
  return !!(perm && authStore.isLoggedIn && !hasFeature(perm))
}

const isExpanded = ref(false)

// 主营是营销与电商，常用工具放在最前；其他能力收在下方分组
const quickGroups = [
  {
    label: '营销',
    items: [
      { name: '小红书工作台', icon: 'Notebook', route: '/xhs/studio', color: '#ff2442' },
      { name: '公众号工作台', icon: 'ChatLineSquare', route: '/wechat/studio', color: '#07c160' },
      { name: '内容生成', icon: 'EditPen', route: '/generate', color: '#d4a857' },
      { name: 'AI短视频工作室', icon: 'VideoPlay', route: '/video-agent', color: '#b89042' },
      { name: 'AI配图', icon: 'Picture', route: '/ai-image', color: '#c97b3a' },
      { name: '广告Agent', icon: 'Promotion', route: '/ad-agent', color: '#c0904a' },
      { name: '视频脚本', icon: 'Film', route: '/video-script', color: '#8a5a2b' },
      { name: 'AI视频', icon: 'VideoCamera', route: '/ai-video', color: '#c97b3a' }
    ]
  },
  {
    label: '电商',
    items: [
      { name: '商品套图', icon: 'Goods', route: '/ecommerce-product-set', color: '#e6a23c' },
      { name: 'A+详情页', icon: 'Document', route: '/ecommerce-aplus', color: '#c97b3a' },
      { name: '模特试穿', icon: 'User', route: '/ecommerce-wearing', color: '#b89042' },
      { name: '详情页生成', icon: 'Tickets', route: '/ecommerce-detail-page', color: '#d4a857' },
      { name: '爆款复刻', icon: 'CopyDocument', route: '/ecommerce-hit-replica', color: '#c0904a' },
      { name: '白底图', icon: 'PictureFilled', route: '/ecommerce-white-bg', color: '#c97b3a' },
      { name: '换背景', icon: 'MagicStick', route: '/ecommerce-change-bg', color: '#8a5a2b' },
      { name: '多视角', icon: 'View', route: '/ecommerce-multi-view', color: '#b89042' }
    ]
  },
  {
    label: '其他',
    items: [
      { name: '智能客服', icon: 'ChatDotRound', route: '/chatbot/chat', color: '#a8742f' },
      { name: '文档助手', icon: 'Document', route: '/office/document', color: '#8a5a2b' },
      { name: '语音合成', icon: 'Microphone', route: '/voice/tts', color: '#d4a857' },
      { name: '代码生成', icon: 'Cpu', route: '/code/generator', color: '#4d6bfe' },
      { name: '技术文档', icon: 'ChatLineRound', route: '/document/generator', color: '#67c23a' },
      { name: '安全审计', icon: 'Lock', route: '/security/audit', color: '#f56c6c' },
      { name: 'Canvas动画', icon: 'Brush', route: '/canvas/animate', color: '#9b59b6' },
      { name: '翻译', icon: 'Operation', route: '/translate/text', color: '#b89042' }
    ]
  }
]

const isActive = (item) => route.path === item.route

const goTo = (item) => {
  if (!authStore.isLoggedIn) {
    authStore.openAuthModal('login', item.route)
    return
  }
  if (isDisabled(item)) {
    ElMessageBox.confirm('该功能需要更高等级会员，是否前往升级？', '权限提示', {
      confirmButtonText: '去升级',
      cancelButtonText: '暂不',
      type: 'warning'
    })
      .then(() => router.push('/membership/upgrade'))
      .catch(() => {})
    return
  }
  if (route.path === item.route) return
  router.push(item.route).catch(() => {
    ElMessage.error('页面加载失败，请刷新后重试')
  })
}
</script>

<template>
  <div
    class="quick-sidebar"
    :class="{ 'is-expanded': isExpanded }"
    @mouseenter="isExpanded = true"
    @mouseleave="isExpanded = false"
  >
    <div class="qs-inner">
      <div class="qs-logo">
        <span class="qs-logo-icon">✨</span>
        <span class="qs-logo-text">快捷工具</span>
      </div>

      <div class="qs-list">
        <div v-for="group in quickGroups" :key="group.label" class="qs-group">
          <div class="qs-group-title">{{ group.label }}</div>
          <div
            v-for="item in group.items"
            :key="item.name"
            class="qs-item"
            :class="{ 'is-active': isActive(item), 'is-disabled': isDisabled(item) }"
            @click="goTo(item)"
          >
            <div class="qs-item-icon" :style="{ '--c': item.color }">
              <el-icon><component :is="item.icon" /></el-icon>
            </div>
            <span class="qs-item-name">{{ item.name }}</span>
            <span v-if="isActive(item)" class="qs-item-dot"></span>
          </div>
        </div>
      </div>

      <div class="qs-divider"></div>

      <div class="qs-footer">
        <div class="qs-item" @click="router.push('/credits')">
          <div class="qs-item-icon" style="--c: #d4a857">
            <el-icon><Coin /></el-icon>
          </div>
          <span class="qs-item-name">积分中心</span>
        </div>
        <div class="qs-item" @click="router.push('/membership/upgrade')">
          <div class="qs-item-icon" style="--c: #c97b3a">
            <el-icon><Crown /></el-icon>
          </div>
          <span class="qs-item-name">会员升级</span>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.quick-sidebar {
  position: fixed;
  left: 20px;
  top: 84px;
  bottom: 24px;
  z-index: 90;
  display: flex;
  align-items: flex-start;
  pointer-events: none;
}

.qs-inner {
  pointer-events: auto;
  width: 60px;
  max-height: 100%;
  overflow-y: auto;
  overflow-x: hidden;
  scrollbar-width: thin;
  scrollbar-color: rgba(212, 168, 87, 0.35) transparent;
  background: rgba(255, 252, 245, 0.95);
  backdrop-filter: blur(12px);
  border: 1px solid rgba(212, 168, 87, 0.25);
  border-radius: 18px;
  box-shadow: 0 8px 32px rgba(26, 24, 20, 0.12);
  padding: 12px 8px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  transition: width 0.3s cubic-bezier(0.4, 0, 0.2, 1), padding 0.3s cubic-bezier(0.4, 0, 0.2, 1);
}

.qs-inner::-webkit-scrollbar {
  width: 4px;
}

.qs-inner::-webkit-scrollbar-thumb {
  background: rgba(212, 168, 87, 0.35);
  border-radius: 2px;
}

.quick-sidebar.is-expanded .qs-inner {
  width: 180px;
  padding: 12px 12px;
}

.qs-logo {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  width: 100%;
  padding: 8px 0 12px;
  border-bottom: 1px solid rgba(212, 168, 87, 0.15);
  margin-bottom: 8px;
}

.qs-logo-icon {
  font-size: 18px;
  flex-shrink: 0;
}

.qs-logo-text {
  font-family: var(--ds-font-display);
  font-size: 13px;
  font-weight: 700;
  color: var(--ds-text);
  white-space: nowrap;
  opacity: 0;
  max-width: 0;
  transition: all 0.25s ease;
}

.quick-sidebar.is-expanded .qs-logo-text {
  opacity: 1;
  max-width: 100px;
}

.qs-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
  width: 100%;
}

.qs-group {
  width: 100%;
}

.qs-group + .qs-group {
  margin-top: 6px;
  padding-top: 6px;
  border-top: 1px dashed rgba(212, 168, 87, 0.2);
}

.qs-group-title {
  width: 100%;
  padding: 2px 10px;
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 1px;
  color: var(--ds-text-tertiary);
  white-space: nowrap;
  overflow: hidden;
  opacity: 0;
  max-height: 0;
  transition: all 0.25s ease;
}

.quick-sidebar.is-expanded .qs-group-title {
  opacity: 1;
  max-height: 20px;
  padding: 6px 10px 2px;
}

.qs-item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px;
  border-radius: 12px;
  cursor: pointer;
  transition: all 0.2s ease;
  width: 100%;
  box-sizing: border-box;
}

.qs-item:hover {
  background: rgba(212, 168, 87, 0.1);
}

.qs-item.is-active {
  background: rgba(212, 168, 87, 0.15);
}

.qs-item.is-disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.qs-item.is-disabled:hover {
  background: transparent;
}

.qs-item-icon {
  flex-shrink: 0;
  width: 32px;
  height: 32px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: color-mix(in srgb, var(--c) 15%, transparent);
  color: var(--c);
  font-size: 16px;
  transition: all 0.2s ease;
}

.qs-item:hover .qs-item-icon {
  transform: scale(1.1);
}

.qs-item-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--ds-text);
  white-space: nowrap;
  opacity: 0;
  max-width: 0;
  transition: all 0.25s ease;
}

.quick-sidebar.is-expanded .qs-item-name {
  opacity: 1;
  max-width: 120px;
}

.qs-item-dot {
  position: absolute;
  right: 10px;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--ds-primary);
  opacity: 0;
  transition: opacity 0.2s ease;
}

.quick-sidebar.is-expanded .qs-item.is-active .qs-item-dot {
  opacity: 1;
}

.qs-divider {
  width: 100%;
  height: 1px;
  background: rgba(212, 168, 87, 0.15);
  margin: 8px 0;
}

.qs-footer {
  display: flex;
  flex-direction: column;
  gap: 2px;
  width: 100%;
}

@media (max-width: 1200px) {
  .quick-sidebar {
    display: none;
  }
}
</style>
