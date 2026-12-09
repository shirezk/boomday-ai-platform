<script setup>
import { onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElConfigProvider } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { useAuthStore } from './store/auth'

const authStore = useAuthStore()
const route = useRoute()
const router = useRouter()

// 与路由守卫保持一致：接口返回 401 时清除登录态并弹出登录框，而不是强制跳转 /login
function handleUnauthorized() {
  authStore.logout()
  const isPublicPage = !!(route.meta && route.meta.public)
  if (!isPublicPage) {
    authStore.openAuthModal('login', route.fullPath)
  }
}

// 有待支付订单被拦截时，提示后跳转订单中心，默认只看待支付
function handlePendingOrder() {
  if (route.path === '/membership/orders' && route.query.status === 'pending') return
  router.push({ path: '/membership/orders', query: { status: 'pending' } })
}

onMounted(() => {
  window.addEventListener('auth:unauthorized', handleUnauthorized)
  window.addEventListener('order:pending', handlePendingOrder)
})
onUnmounted(() => {
  window.removeEventListener('auth:unauthorized', handleUnauthorized)
  window.removeEventListener('order:pending', handlePendingOrder)
})
</script>

<template>
  <el-config-provider :locale="zhCn">
    <router-view />
  </el-config-provider>
</template>
