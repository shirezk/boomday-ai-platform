<script setup>
import { useRouter } from 'vue-router'

const router = useRouter()

function goHome() {
  router.replace('/dashboard')
}
</script>

<template>
  <div class="std-page">
    <div class="forbidden">
      <span class="forbidden-code">403</span>
      <h1 class="forbidden-title">无权访问该页面</h1>
      <p class="forbidden-desc">当前账号未被授予该页面的访问权限，请联系超级管理员调整角色权限。</p>
      <el-button type="primary" @click="goHome">返回仪表盘</el-button>
    </div>
  </div>
</template>

<style scoped>
.forbidden {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  min-height: 60vh;
  text-align: center;
}

.forbidden-code {
  font-family: var(--ds-font-display);
  font-size: 72px;
  font-weight: 700;
  color: var(--ds-primary);
  line-height: 1;
}

.forbidden-title {
  margin: 0;
  font-size: 22px;
  font-weight: 600;
  color: var(--ds-text);
}

.forbidden-desc {
  margin: 0 0 8px;
  font-size: 14px;
  color: var(--ds-text-secondary);
  max-width: 420px;
  line-height: 1.6;
}
</style>
