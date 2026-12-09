<script setup>
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../store/auth'

const router = useRouter()
const authStore = useAuthStore()

onMounted(() => {
  // 登录页已废弃，统一重定向到首页并触发 AuthModal
  if (!authStore.isLoggedIn) {
    authStore.openAuthModal('login')
  }
  router.replace('/home')
})
</script>

<template>
  <div class="login-redirect"></div>
</template>

<style scoped>
.login-redirect {
  min-height: 100vh;
  background: var(--ds-bg-page);
}
</style>
