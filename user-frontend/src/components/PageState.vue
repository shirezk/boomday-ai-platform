<script setup>
/**
 * 通用页面状态容器
 * 统一处理加载 / 错误 / 空态三种展示，正常时渲染默认插槽。
 */
defineProps({
  // 是否加载中（显示骨架屏）
  loading: {
    type: Boolean,
    default: false
  },
  // 是否空数据（显示空态文案）
  empty: {
    type: Boolean,
    default: false
  },
  // 是否加载失败（显示错误与重试）
  error: {
    type: Boolean,
    default: false
  },
  // 空态提示文案
  emptyText: {
    type: String,
    default: '暂无数据'
  }
})

const emit = defineEmits(['retry'])
</script>

<template>
  <div class="page-state">
    <div v-if="loading" class="page-state__loading">
      <el-skeleton animated :rows="4" />
    </div>

    <div v-else-if="error" class="page-state__error">
      <slot name="error">
        <p class="page-state__text">加载失败，请稍后重试</p>
        <el-button type="primary" plain size="small" @click="emit('retry')">重试</el-button>
      </slot>
    </div>

    <div v-else-if="empty" class="page-state__empty">
      <slot name="empty">
        <p class="page-state__text">{{ emptyText }}</p>
      </slot>
    </div>

    <slot v-else />
  </div>
</template>

<style scoped>
.page-state {
  width: 100%;
}

.page-state__loading {
  padding: 8px 0;
}

.page-state__error,
.page-state__empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 48px 16px;
  border: 1px dashed var(--ds-border, #ebe5d6);
  border-radius: var(--ds-radius, 14px);
  background: var(--ds-bg, #fdfcf8);
  text-align: center;
}

.page-state__text {
  margin: 0;
  font-size: 13px;
  color: var(--ds-text-tertiary, #9a9483);
}

.page-state__error .page-state__text {
  color: var(--ds-text-secondary, #6f6a5c);
}
</style>
