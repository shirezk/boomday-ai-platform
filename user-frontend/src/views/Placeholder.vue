<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()
const title = computed(() => route.meta?.title || '功能')
</script>

<template>
  <div class="placeholder-page">
    <div class="placeholder-card">
      <div class="ph-icon">🚧</div>
      <h2 class="ph-title">{{ title }} 即将上线</h2>
      <p class="ph-desc">该模块正在紧锣密鼓地开发中，敬请期待。</p>
      <el-button type="primary" size="small" @click="router.push('/home')">返回工作台</el-button>
    </div>
  </div>
</template>

<style scoped>
.placeholder-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 68px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
  display: flex;
  justify-content: center;
  align-items: flex-start;
}

.placeholder-card {
  background: var(--ds-bg-elevated);
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 56px 48px;
  text-align: center;
  box-shadow: var(--ds-shadow);
  max-width: 480px;
  width: 100%;
  animation: fadeInUp 0.5s ease both;
}

.ph-icon {
  font-size: 48px;
  margin-bottom: 16px;
}

.ph-title {
  font-family: var(--ds-font-display);
  font-size: 20px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 8px;
}

.ph-desc {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  margin: 0 0 20px;
  line-height: 1.7;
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
</style>
