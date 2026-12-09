<script setup>
import { ref } from 'vue'

const props = defineProps({
  defaultView: {
    type: String,
    default: 'table'
  }
})

const emit = defineEmits(['change'])

const viewMode = ref(props.defaultView)

const toggleView = (mode) => {
  viewMode.value = mode
  emit('change', mode)
}
</script>

<template>
  <div class="view-toggle">
    <button
      class="vt-btn"
      :class="{ active: viewMode === 'table' }"
      title="表格视图"
      @click="toggleView('table')"
    >
      <el-icon><List /></el-icon>
    </button>
    <button
      class="vt-btn"
      :class="{ active: viewMode === 'card' }"
      title="卡片视图"
      @click="toggleView('card')"
    >
      <el-icon><Grid /></el-icon>
    </button>
  </div>
</template>

<style scoped>
.view-toggle {
  display: flex;
  align-items: center;
  gap: 2px;
  padding: 2px;
  background: var(--ds-bg-elevated, #f5f5f5);
  border-radius: 8px;
  border: 1px solid var(--ds-border, #e4e4e4);
}

.vt-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 28px;
  border: none;
  background: transparent;
  color: var(--ds-text-tertiary, #999);
  cursor: pointer;
  border-radius: 6px;
  font-size: 14px;
  transition: all 0.2s ease;
}

.vt-btn:hover {
  color: var(--ds-text-secondary, #666);
  background: var(--ds-bg, #fff);
}

.vt-btn.active {
  background: var(--ds-bg, #fff);
  color: var(--ds-primary, #d4a857);
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
}
</style>
