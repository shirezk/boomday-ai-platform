<script setup>
import { computed } from 'vue'

const props = defineProps({
  done: { type: Number, default: 0 },
  total: { type: Number, default: 0 },
  failed: { type: Number, default: 0 }
})

const percentage = computed(() => {
  if (!props.total) return 0
  return Math.min(100, Math.round((props.done / props.total) * 100))
})

const skeletonCount = computed(() => {
  const remaining = Math.max(0, props.total - props.done)
  return Math.min(6, Math.max(2, remaining))
})
</script>

<template>
  <div class="progress-card">
    <div class="progress-head">
      <div>
        <span class="progress-title">正在生成</span>
        <span class="progress-sub">{{ done }} / {{ total }} 张已完成</span>
      </div>
      <span v-if="failed > 0" class="progress-failed">失败 {{ failed }} 张</span>
    </div>

    <el-progress :percentage="percentage" :stroke-width="8" :show-text="false" color="#d4a857" />

    <div class="skeleton-grid">
      <div v-for="i in skeletonCount" :key="i" class="skeleton-item">
        <div class="skeleton-shimmer"></div>
        <div class="skeleton-line"></div>
      </div>
    </div>

    <p class="progress-tip">生成过程中可继续修改参数，完成后结果将自动展示</p>
  </div>
</template>

<style scoped>
.progress-card {
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 16px;
  padding: 20px;
  box-shadow: var(--ds-shadow);
}
.progress-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}
.progress-title {
  display: block;
  font-size: 16px;
  font-weight: 700;
  color: var(--ds-text);
}
.progress-sub {
  display: block;
  margin-top: 4px;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
.progress-failed {
  padding: 3px 9px;
  border-radius: 999px;
  background: rgba(245, 87, 108, 0.1);
  color: #f5576c;
  font-size: 11px;
  white-space: nowrap;
}
.skeleton-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  margin-top: 18px;
}
.skeleton-item {
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  overflow: hidden;
  background: var(--ds-bg-page);
}
.skeleton-shimmer {
  aspect-ratio: 1 / 1;
  background: linear-gradient(100deg, #f3efe4 20%, #faf7ef 40%, #f3efe4 60%);
  background-size: 200% 100%;
  animation: shimmer 1.4s ease-in-out infinite;
}
.skeleton-line {
  height: 10px;
  margin: 10px;
  border-radius: 999px;
  background: #f1ede3;
}
.progress-tip {
  margin: 14px 0 0;
  font-size: 12px;
  color: var(--ds-text-tertiary);
}
@keyframes shimmer {
  0% {
    background-position: 150% 0;
  }
  100% {
    background-position: -50% 0;
  }
}
@media (max-width: 768px) {
  .skeleton-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
