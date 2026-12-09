<script setup>
import { computed } from 'vue'
/**
 * 通用表格骨架屏组件
 * 基于 el-skeleton 封装，支持自定义行数与列数
 */
const props = defineProps({
  // 骨架屏行数
  rows: {
    type: Number,
    default: 5
  },
  // 骨架屏列数
  columns: {
    type: Number,
    default: 4
  },
  // 是否处于加载中（true 显示骨架，false 显示真实内容）
  loading: {
    type: Boolean,
    default: true
  }
})

// 供 <style> 中 v-bind() 使用
const gridTemplate = computed(() => `repeat(${props.columns}, 1fr)`)
</script>

<template>
  <el-skeleton :loading="loading" animated>
    <template #template>
      <div class="skeleton-table">
        <!-- 表头 -->
        <div class="skeleton-table__header">
          <div v-for="c in columns" :key="'h' + c" class="skeleton-table__cell">
            <el-skeleton-item variant="text" style="width: 70%" />
          </div>
        </div>
        <!-- 表体 -->
        <div v-for="r in rows" :key="'r' + r" class="skeleton-table__row">
          <div v-for="c in columns" :key="r + '-' + c" class="skeleton-table__cell">
            <el-skeleton-item variant="text" :style="{ width: c === 1 ? '50%' : '80%' }" />
          </div>
        </div>
      </div>
    </template>
    <template #default>
      <slot />
    </template>
  </el-skeleton>
</template>

<style scoped>
.skeleton-table {
  width: 100%;
  border: 1px solid var(--ds-border, #e7e9f2);
  border-radius: var(--ds-radius, 14px);
  overflow: hidden;
  background: var(--ds-bg, #fff);
}

.skeleton-table__header,
.skeleton-table__row {
  display: grid;
  grid-template-columns: v-bind(gridTemplate);
  align-items: center;
  padding: 14px 16px;
}

.skeleton-table__header {
  background: #f7f8fc;
  border-bottom: 1px solid var(--ds-border, #e7e9f2);
}

.skeleton-table__row {
  border-bottom: 1px solid var(--ds-border, #e7e9f2);
}

.skeleton-table__row:last-child {
  border-bottom: none;
}
</style>
