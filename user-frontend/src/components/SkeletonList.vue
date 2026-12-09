<script setup>
/**
 * 通用列表骨架屏组件
 * 基于 el-skeleton 封装，支持自定义条数与加载状态
 */
const props = defineProps({
  // 骨架屏条数
  count: {
    type: Number,
    default: 4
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
      <ul class="skeleton-list">
        <li v-for="i in count" :key="i" class="skeleton-list__item">
          <el-skeleton-item variant="circle" width="36px" height="36px" />
          <div class="skeleton-list__content">
            <el-skeleton-item variant="h3" style="width: 40%" />
            <el-skeleton-item variant="text" style="width: 75%; margin-top: 8px" />
          </div>
          <el-skeleton-item variant="rect" style="width: 56px; height: 24px; border-radius: 6px" />
        </li>
      </ul>
    </template>
    <template #default>
      <slot />
    </template>
  </el-skeleton>
</template>

<style scoped>
.skeleton-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.skeleton-list__item {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px 16px;
  border: 1px solid var(--ds-border, #e7e9f2);
  border-radius: var(--ds-radius, 14px);
  background: var(--ds-bg, #fff);
}

.skeleton-list__content {
  flex: 1;
}
</style>
