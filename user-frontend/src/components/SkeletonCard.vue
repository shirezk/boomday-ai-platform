<script setup>
/**
 * 通用卡片骨架屏组件
 * 基于 el-skeleton 封装，支持自定义行数、头像与加载状态
 */
defineProps({
  // 骨架屏行数
  rows: {
    type: Number,
    default: 3
  },
  // 是否显示头像占位
  avatar: {
    type: Boolean,
    default: true
  },
  // 是否处于加载中（true 显示骨架，false 显示真实内容）
  loading: {
    type: Boolean,
    default: true
  }
})
</script>

<template>
  <el-skeleton :loading="loading" animated>
    <template #template>
      <div class="skeleton-card">
        <div class="skeleton-card__header">
          <el-skeleton-item v-if="avatar" variant="circle" width="40px" height="40px" />
          <div class="skeleton-card__title">
            <el-skeleton-item variant="h3" style="width: 50%" />
            <el-skeleton-item variant="text" style="width: 30%; margin-top: 8px" />
          </div>
        </div>
        <div class="skeleton-card__body">
          <el-skeleton-item
            v-for="i in rows"
            :key="i"
            variant="text"
            :style="{ width: i === rows ? '60%' : '100%' }"
          />
        </div>
        <div class="skeleton-card__footer">
          <el-skeleton-item variant="text" style="width: 80px" />
          <el-skeleton-item variant="rect" style="width: 72px; height: 28px; border-radius: 8px" />
        </div>
      </div>
    </template>
    <template #default>
      <slot />
    </template>
  </el-skeleton>
</template>

<style scoped>
.skeleton-card {
  padding: 18px;
  border: 1px solid var(--ds-border, #e7e9f2);
  border-radius: var(--ds-radius, 14px);
  background: var(--ds-bg, #fff);
}

.skeleton-card__header {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}

.skeleton-card__title {
  flex: 1;
}

.skeleton-card__body {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 16px;
}

.skeleton-card__footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
</style>
